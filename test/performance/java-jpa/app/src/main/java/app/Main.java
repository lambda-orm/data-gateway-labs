package app;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.Persistence;
import java.io.IOException;
import java.time.LocalDate;
import java.util.Map;

/**
 * Runs one query of raw/cases.json (the variable CASE) with JPA: the same rows of the client, asked in JPQL and read into
 * entities. Each execution has its own EntityManager, so that its context does not keep the entities of the others.
 */
public final class Main {
	private Main() {
	}

	public static void main(String[] args) throws IOException {
		Map<String, String> properties = Map.of("lambdaorm.gateway.url", System.getenv("DATA_GATEWAY_URL") + "?timeout=600000",
			"lambdaorm.gateway.apiKey", System.getenv("DATA_GATEWAY_API_KEY"));
		// each unit has only the relations that its queries need: the provider reads the ones to one also when they are LAZY
		String unit = System.getenv("CASE").startsWith("include.") ? "tree" : "tpch";
		try (EntityManagerFactory factory = Persistence.createEntityManagerFactory(unit, properties)) {
			Bench.run((test, reading) -> {
				try (EntityManager em = factory.createEntityManager()) {
					execute(em, test, reading);
				}
			});
		}
	}

	private static void execute(EntityManager em, JsonNode test, Bench.Reading reading) {
		if (test.get("operation").asText().equals("stream")) throw new UnsupportedOperationException("JPA does not read by batches");
		if (test.path("data").has("flag")) throw new UnsupportedOperationException("JPA does not filter a relation that it fetches");
		int size = test.get("size").asInt();
		switch (test.get("shape").asText()) {
			case "flat" -> reading.take(em.createQuery("SELECT l FROM LineItems l ORDER BY l.orderKey, l.lineNumber", LineItem.class)
				.setMaxResults(size).getResultList(), l -> l.extendedPrice);
			case "narrow" -> reading.take(em.createQuery(
				"SELECT NEW app.LinePrice(l.orderKey, l.lineNumber, l.extendedPrice) FROM LineItems l ORDER BY l.orderKey, l.lineNumber",
				LinePrice.class).setMaxResults(size).getResultList(), LinePrice::extendedPrice);
			case "nested" -> reading.take(em.createQuery(
				"SELECT DISTINCT o FROM Orders o JOIN FETCH o.customer JOIN FETCH o.lineItems WHERE o.orderKey <= :last", Order.class)
				.setParameter("last", test.get("data").get("last").asInt()).getResultList(),
				o -> o.customer.acctBal + o.lineItems.stream().mapToDouble(l -> l.extendedPrice).sum());
			case "chain" -> reading.take(em.createQuery("""
				SELECT l FROM LineItems l JOIN FETCH l.order o JOIN FETCH o.customer c JOIN FETCH c.nation n JOIN FETCH n.region
				  JOIN FETCH l.part JOIN FETCH l.supplier s JOIN FETCH s.nation m JOIN FETCH m.region
				WHERE l.orderKey <= :last""", app.tree.LineItem.class).setParameter("last", test.get("data").get("last").asInt()).getResultList(),
				l -> l.extendedPrice + l.order.totalPrice + l.order.customer.acctBal + l.order.customer.nation.region.regionKey
					+ l.part.retailPrice + l.supplier.acctBal + l.supplier.nation.region.regionKey);
			case "tree" -> reading.take(em.createQuery("""
				SELECT DISTINCT c FROM Customers c JOIN FETCH c.nation n JOIN FETCH n.region LEFT JOIN FETCH c.orders o
				  LEFT JOIN FETCH o.lineItems l LEFT JOIN FETCH l.part LEFT JOIN FETCH l.supplier
				WHERE c.custKey <= :last""", app.tree.Customer.class).setParameter("last", test.get("data").get("last").asInt()).getResultList(),
				c -> c.acctBal + c.nation.region.regionKey + c.orders.stream().mapToDouble(o -> o.totalPrice + o.lineItems.stream()
					.mapToDouble(l -> l.extendedPrice + l.part.retailPrice + l.supplier.acctBal).sum()).sum());
			case "aggregate" -> reading.take(em.createQuery("""
				SELECT NEW app.Pricing(l.returnFlag, l.lineStatus, SUM(l.quantity), SUM(l.extendedPrice),
				  SUM(l.extendedPrice * (1 - l.discount)), SUM(l.extendedPrice * (1 - l.discount) * (1 + l.tax)),
				  AVG(l.quantity), AVG(l.extendedPrice), AVG(l.discount), COUNT(l))
				FROM LineItems l WHERE l.shipDate <= :until GROUP BY l.returnFlag, l.lineStatus ORDER BY l.returnFlag, l.lineStatus""",
				Pricing.class).setParameter("until", LocalDate.parse(test.get("data").get("until").asText())).getResultList(),
				Pricing::sumCharge);
			default -> throw new UnsupportedOperationException("JPA does not bring some columns, or the totals, of a relation");
		}
	}
}
