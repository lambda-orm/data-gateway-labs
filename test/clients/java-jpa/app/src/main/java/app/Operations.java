package app;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.IntNode;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityGraph;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.Query;
import jakarta.persistence.Subgraph;
import jakarta.persistence.Tuple;
import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

/**
 * Each operation of the cases as an application of JPA does it: the text of λORM only says which one it is. The writes
 * of entities are persist and merge; the others are the JPQL of queries.json. One without its translation is an error:
 * a new case does not pass unseen.
 */
final class Operations {
	private static final Map<String, Class<?>> ENTITIES = Stream.of(Region.class, Nation.class, Part.class, Supplier.class,
		PartSupp.class, Customer.class, Order.class, LineItem.class, Note.class)
		.collect(Collectors.toMap(type -> type.getAnnotation(Entity.class).name(), type -> type));
	private static final Pattern WRITE = Pattern.compile("(\\w+)\\.(insert|bulkInsert|update|upsert|bulkMerge|bulkDelete)\\(\\)(\\.include\\(p => p\\.lineItems\\))?");
	/** The keys that the cases write: each case has its own */
	private static final Pattern KEY = Pattern.compile("\\b9\\d{8}\\b");
	private static final Pattern DATE = Pattern.compile("\\d{4}-\\d\\d-\\d\\d");

	/** What an operation returned, and how many rows it was */
	record Result(JsonNode value, Integer rows) {
	}

	/** An error of the application, and not of JPA */
	static final class ApplicationException extends RuntimeException {
		private static final long serialVersionUID = 1L;

		ApplicationException(String message) {
			super(message);
		}
	}

	private final EntityManagerFactory factory;
	private final JsonNode queries;

	Operations(EntityManagerFactory factory) throws IOException {
		this.factory = factory;
		try (InputStream file = Operations.class.getResourceAsStream("/queries.json")) {
			this.queries = Json.MAPPER.readTree(file);
		}
	}

	Result run(JsonNode step) {
		String text = step.get("query").asText();
		JsonNode data = step.path("data");
		switch (step.get("operation").asText()) {
			case "stream":
				throw new UnsupportedOperationException("JPA does not read by batches");
			case "executeScript":
				return script(text, data);
			default:
				Matcher write = WRITE.matcher(text);
				return write.matches() ? write(ENTITIES.get(write.group(1)), write.group(2), data) : query(text, data);
		}
	}

	/** What JPQL is sent for a query of λORM, for errors.log */
	String sent(String text) {
		return queries.path(template(text)).path("jpql").asText(null);
	}

	private Result write(Class<?> type, String operation, JsonNode data) {
		List<Object> entities = new ArrayList<>();
		if (data.isArray()) for (JsonNode row : data) entities.add(Json.entity(type, row));
		else entities.add(Json.entity(type, data));
		return transaction(em -> {
			for (Object entity : entities) {
				if (operation.endsWith("nsert")) em.persist(entity);
				else if (operation.equals("bulkDelete")) em.remove(em.getReference(type, factory.getPersistenceUnitUtil().getIdentifier(entity)));
				else em.merge(entity);
			}
			// JPA does not say how many rows it wrote: a commit that ends well wrote them all
			return operation.equals("update") || operation.equals("bulkDelete") ? new Result(IntNode.valueOf(entities.size()), null) : new Result(null, entities.size());
		});
	}

	private Result query(String text, JsonNode data) {
		JsonNode query = queries.get(template(text));
		if (query == null) throw new IllegalStateException("queries.json has no translation of " + text);
		if (query.has("unsupported")) throw new UnsupportedOperationException(query.get("unsupported").asText());
		if (query.has("find")) return find(ENTITIES.get(query.get("find").asText()), query.get("id"), data);
		String jpql = query.get("jpql").asText();
		if (!jpql.startsWith("SELECT")) {
			return transaction(em -> new Result(IntNode.valueOf(parameters(em.createQuery(jpql), text, data).executeUpdate()), null));
		}
		try (EntityManager em = factory.createEntityManager()) {
			boolean entities = jpql.matches("SELECT (DISTINCT )?\\w+ FROM .*");
			Query select = parameters(entities ? em.createQuery(jpql) : em.createQuery(jpql, Tuple.class), text, data);
			if (query.has("max")) select.setFirstResult(query.get("first").asInt()).setMaxResults(query.get("max").asInt());
			if (query.has("graph")) select.setHint("jakarta.persistence.fetchgraph", graph(em, query.get("graph")));
			return rows(Json.of(select.getResultList(), query.get("read")));
		}
	}

	private Result find(Class<?> type, JsonNode id, JsonNode data) {
		try (EntityManager em = factory.createEntityManager()) {
			Object key;
			if (type == PartSupp.class) {
				PartSuppId composite = new PartSuppId();
				composite.partKey = data.get(id.get("partKey").asText()).asInt();
				composite.suppKey = data.get(id.get("suppKey").asText()).asInt();
				key = composite;
			} else {
				key = data.get(id.elements().next().asText()).asInt();
			}
			Object found = em.find(type, key);
			return rows(Json.of(found == null ? List.of() : List.of(found), null));
		}
	}

	private Result script(String text, JsonNode data) {
		return transaction(em -> {
			em.persist(Json.entity(Region.class, data.get("region")));
			em.flush();
			if (text.contains("throw")) throw new ApplicationException("fails after the insert");
			if (text.contains("updateAll")) {
				int key = data.get("region").get("regionKey").asInt();
				em.createQuery("UPDATE Regions r SET r.name = :name WHERE r.regionKey = :key").setParameter("name", "changed")
					.setParameter("key", key).executeUpdate();
				return rows(Json.of(em.createQuery("SELECT r.regionKey AS regionKey, r.name AS name FROM Regions r WHERE r.regionKey = :key",
					Tuple.class).setParameter("key", key).getResultList(), null));
			}
			em.clear();     // the second insert has to get to the database, and not to end in the context
			em.persist(Json.entity(Region.class, data.get("region")));
			return new Result(null, null);
		});
	}

	private <T> T transaction(Function<EntityManager, T> work) {
		try (EntityManager em = factory.createEntityManager()) {
			em.getTransaction().begin();
			try {
				T result = work.apply(em);
				em.getTransaction().commit();
				return result;
			} finally {
				if (em.getTransaction().isActive()) em.getTransaction().rollback();
			}
		}
	}

	private static Result rows(JsonNode rows) {
		return new Result(rows, rows.size());
	}

	/** The text of a query, the same for all the cases: with $1 and $2 for the keys they write */
	private static String template(String text) {
		int[] number = {0};
		return KEY.matcher(text).replaceAll(key -> "\\$" + ++number[0]);
	}

	private static Query parameters(Query query, String text, JsonNode data) {
		Matcher key = KEY.matcher(text);
		for (int number = 1; key.find(); number++) query.setParameter("k" + number, Integer.valueOf(key.group()));
		data.properties().forEach(value -> query.setParameter(value.getKey(), parameter(value.getValue())));
		return query;
	}

	private static Object parameter(JsonNode value) {
		if (value.isArray()) return StreamSupport.stream(value.spliterator(), false).map(Operations::parameter).toList();
		if (value.isTextual()) return DATE.matcher(value.asText()).matches() ? LocalDate.parse(value.asText()) : value.asText();
		return value.asInt();
	}

	/** The relations that come with the orders: customer.nation is the customer and its nation */
	private static EntityGraph<Order> graph(EntityManager em, JsonNode paths) {
		EntityGraph<Order> graph = em.createEntityGraph(Order.class);
		for (JsonNode path : paths) {
			String[] names = path.asText().split("\\.");
			Subgraph<?> relation = graph.addSubgraph(names[0]);
			relation.addAttributeNodes(names[1]);
		}
		return graph;
	}
}
