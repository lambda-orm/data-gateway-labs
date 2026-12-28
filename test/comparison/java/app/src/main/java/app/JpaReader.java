package app;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.Persistence;
import jakarta.persistence.TypedQuery;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;
import java.util.function.ToDoubleFunction;

/**
 * JPA, the same code and the same entities for the two providers: the one of the gateway and Hibernate. Each execution has its
 * own EntityManager, as a request of an application has. The entities are read by their getters: a proxy of Hibernate has its
 * fields empty.
 */
final class JpaReader implements Reader {
	private final String unit;
	private final AtomicLong trips;
	private final EntityManagerFactory factory;

	/** batch: the LAZY collections that Hibernate reads at once, or the rows that it writes; without it, its default: one by one */
	JpaReader(String unit, Integer batch) {
		this.unit = unit;
		Map<String, Object> properties = new HashMap<>();
		if (unit.equals("hibernate")) {
			trips = Statements.COUNT;
			properties.put("jakarta.persistence.jdbc.url", System.getenv("DATABASE_URL"));
			if (batch != null) {
				properties.put("hibernate.default_batch_fetch_size", batch);
				properties.put("hibernate.jdbc.batch_size", batch);
				properties.put("hibernate.order_inserts", true);
				properties.put("hibernate.order_updates", true);
			}
		} else {
			trips = new AtomicLong();
			properties.put("lambdaorm.gateway.url", System.getenv("DATA_GATEWAY_URL") + "?timeout=600000");
			properties.put("lambdaorm.gateway.apiKey", System.getenv("DATA_GATEWAY_API_KEY"));
			// it is asked for once in each request: it counts them
			properties.put("lambdaorm.gateway.traceparent", (Supplier<String>) () -> {
				trips.incrementAndGet();
				return null;
			});
		}
		factory = Persistence.createEntityManagerFactory(unit, properties);
	}

	@Override
	public void read(JsonNode query, Integer key, Result result) {
		try (EntityManager em = factory.createEntityManager()) {
			switch (query.get("shape").asText()) {
				case "find" -> result.add(em.find(Order.class, key).getTotalPrice());
				case "line" -> rows(em, query, key, result, LineItem.class, l -> l.getExtendedPrice());
				case "stream" -> stream(em, query, result);
				case "price" -> rows(em, query, key, result, LinePrice.class, LinePrice::extendedPrice);
				case "order" -> rows(em, query, key, result, Order.class, o -> o.getTotalPrice());
				case "orderCustomer" -> rows(em, query, key, result, Order.class, o -> o.getTotalPrice() + o.getCustomer().getAcctBal());
				// without a JOIN FETCH in its JPQL, the lines are read here, when they are used
				case "orderLines" -> rows(em, query, key, result, Order.class, o -> o.getTotalPrice() + total(o.getLineItems(), l -> l.getExtendedPrice()));
				case "orderFull" -> rows(em, query, key, result, Order.class,
					o -> o.getTotalPrice() + o.getCustomer().getAcctBal() + total(o.getLineItems(), l -> l.getExtendedPrice()));
				case "chain" -> rows(em, query, key, result, LineItem.class,
					l -> l.getExtendedPrice() + l.getOrder().getTotalPrice() + l.getOrder().getCustomer().getAcctBal() + l.getOrder().getCustomer().getNation().getRegion().getRegionKey()
						+ l.getPart().getRetailPrice() + l.getSupplier().getAcctBal() + l.getSupplier().getNation().getRegion().getRegionKey());
				case "tree" -> rows(em, query, key, result, Customer.class,
					c -> c.getAcctBal() + c.getNation().getRegion().getRegionKey() + total(c.getOrders(), o -> o.getTotalPrice()
						+ total(o.getLineItems(), l -> l.getExtendedPrice() + l.getPart().getRetailPrice() + l.getSupplier().getAcctBal())));
				case "deep" -> rows(em, query, key, result, app.Supplier.class,
					s -> s.getAcctBal() + total(s.getLineItems(), l -> l.getExtendedPrice() + l.getPart().getRetailPrice() + l.getOrder().getTotalPrice()
						+ l.getOrder().getCustomer().getAcctBal() + l.getOrder().getCustomer().getNation().getRegion().getRegionKey()));
				case "detail" -> rows(em, query, key, result, LineDetail.class, LineDetail::extendedPrice);
				case "top" -> rows(em, query, key, result, TopOrder.class, TopOrder::revenue);
				case "pricing" -> rows(em, query, key, result, Pricing.class, Pricing::sumCharge);
				case "nation" -> rows(em, query, key, result, NationTotal.class, n -> n.total() + n.lines());
				case "customerTotal" -> rows(em, query, key, result, CustomerTotal.class, c -> c.total() + c.orders());
				case "status" -> rows(em, query, key, result, StatusTotal.class, s -> s.total() + s.orders());
				case "partLine" -> rows(em, query, key, result, PartLine.class, PartLine::extendedPrice);
				default -> throw new IllegalArgumentException(query.get("shape").asText());
			}
		}
	}

	private static <T> double total(List<T> rows, ToDoubleFunction<T> value) {
		double sum = 0;
		for (T row : rows) sum += value.applyAsDouble(row);
		return sum;
	}

	/** The JPQL of the query: the one of the provider when it has its own, or the one of both */
	private JsonNode jpql(JsonNode query) {
		return query.has(unit) ? query.get(unit) : query.get("jpql");
	}

	private static <T> TypedQuery<T> prepare(EntityManager em, JsonNode query, String text, Integer key, Class<T> type) {
		TypedQuery<T> typed = em.createQuery(text, type);
		query.path("data").properties().forEach(entry -> {
			if (text.contains(":" + entry.getKey())) typed.setParameter(entry.getKey(), value(entry.getValue()));
		});
		if (key != null) typed.setParameter("key", key);
		if (query.has("size")) typed.setMaxResults(query.get("size").asInt());
		return typed;
	}

	private static Object value(JsonNode value) {
		if (value.isInt()) return value.asInt();
		if (value.isNumber()) return value.asDouble();
		return value.asText().matches("\\d{4}-\\d\\d-\\d\\d") ? LocalDate.parse(value.asText()) : value.asText();
	}

	/**
	 * A list of JPQL reads a tree with two lists, that Hibernate cannot bring in one: the first gives the rows, and the others
	 * fill the relations of the entities that the context already has.
	 */
	private <T> void rows(EntityManager em, JsonNode query, Integer key, Result result, Class<T> type, ToDoubleFunction<T> value) {
		JsonNode jpql = jpql(query);
		List<T> rows;
		if (jpql.isArray()) {
			rows = prepare(em, query, jpql.get(0).asText(), key, type).getResultList();
			for (int i = 1; i < jpql.size(); i++) prepare(em, query, jpql.get(i).asText(), key, Object.class).getResultList();
		} else {
			rows = prepare(em, query, jpql.asText(), key, type).getResultList();
		}
		for (T row : rows) result.add(value.applyAsDouble(row));
	}

	/** The rows one at a time: the context is emptied each 1 000, and the cursor of PostgreSQL needs a transaction */
	private void stream(EntityManager em, JsonNode query, Result result) {
		TypedQuery<LineItem> typed = prepare(em, query, jpql(query).asText(), null, LineItem.class);
		if (unit.equals("hibernate")) {
			typed.setHint("org.hibernate.fetchSize", 1000).setHint("org.hibernate.readOnly", true);
			em.getTransaction().begin();
		} else {
			typed.setHint("lambdaorm.gateway.readOnly", true);
		}
		try (var lines = typed.getResultStream()) {
			lines.forEach(line -> {
				result.add(line.getExtendedPrice());
				if (result.rows % 1000 == 0) em.clear();
			});
		}
		if (unit.equals("hibernate")) em.getTransaction().commit();
	}

	@Override
	public Writer writer() {
		return new JpaWriter(factory);
	}

	@Override
	public long trips() {
		return trips.get();
	}

	@Override
	public void close() {
		factory.close();
	}
}
