package app;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.lambdaorm.gateway.GatewayClient;
import io.github.lambdaorm.gateway.GatewayOptions;
import java.io.IOException;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.function.ToDoubleFunction;

/** Runs one query of raw/cases.json (the variable CASE) with the client: its rows, read into objects. */
public final class Main {
	private final GatewayClient client;

	private Main(GatewayClient client) {
		this.client = client;
	}

	public static void main(String[] args) throws IOException {
		GatewayOptions options = GatewayOptions.builder().apiKey(System.getenv("DATA_GATEWAY_API_KEY"))
			.timeout(Duration.ofMinutes(10)).build();
		try (GatewayClient client = GatewayClient.connect(System.getenv("DATA_GATEWAY_URL"), options)) {
			Bench.run(new Main(client)::execute);
		}
	}

	private void execute(JsonNode test, Bench.Reading reading) {
		switch (test.get("shape").asText()) {
			case "flat" -> read(test, reading, Model.LineItem.class, Model.LineItem[].class, l -> l.extendedPrice);
			case "narrow" -> read(test, reading, Model.LinePrice.class, Model.LinePrice[].class, l -> l.extendedPrice);
			case "nested" -> read(test, reading, Model.Order.class, Model.Order[].class,
				o -> o.customer.acctBal + o.lineItems.stream().mapToDouble(l -> l.extendedPrice).sum());
			case "chain" -> read(test, reading, Model.LineItem.class, Model.LineItem[].class,
				l -> l.extendedPrice + l.order.totalPrice + l.order.customer.acctBal + l.order.customer.nation.region.regionKey
					+ l.part.retailPrice + l.supplier.acctBal + l.supplier.nation.region.regionKey);
			case "tree" -> read(test, reading, Model.Customer.class, Model.Customer[].class,
				c -> c.acctBal + (c.nation == null ? 0 : c.nation.region.regionKey) + total(c.orders, o -> o.totalPrice + total(o.lineItems,
					l -> l.extendedPrice + (l.part == null ? 0 : l.part.retailPrice) + (l.supplier == null ? 0 : l.supplier.acctBal))));
			case "brief" -> read(test, reading, Model.BriefCustomer.class, Model.BriefCustomer[].class,
				c -> c.acctBal + total(c.orders, o -> o.totalPrice + total(o.lineItems, l -> l.extendedPrice)));
			case "years" -> read(test, reading, Model.CustomerYears.class, Model.CustomerYears[].class,
				c -> total(c.orders, y -> y.orders + y.total));
			case "modes" -> read(test, reading, Model.CustomerModes.class, Model.CustomerModes[].class,
				c -> total(c.orders, o -> o.totalPrice + groups(o.lineItems)));
			case "brands" -> read(test, reading, Model.SupplierBrands.class, Model.SupplierBrands[].class, s -> groups(s.lineItems));
			case "regions" -> read(test, reading, Model.RegionTotals.class, Model.RegionTotals[].class,
				r -> total(r.nations, n -> groups(n.customers) + groups(n.suppliers)));
			default -> read(test, reading, Model.Pricing.class, Model.Pricing[].class, p -> p.sumCharge);
		}
	}

	private static <T> double total(List<T> rows, ToDoubleFunction<T> value) {
		return rows.stream().mapToDouble(value).sum();
	}

	private static double groups(List<Model.Group> rows) {
		return total(rows, g -> g.lines + g.total);
	}

	private <T> void read(JsonNode test, Bench.Reading reading, Class<T> type, Class<T[]> list, ToDoubleFunction<T> value) {
		String query = test.get("query").asText();
		JsonNode data = test.get("data");
		if (test.get("operation").asText().equals("stream")) {
			try (var stream = client.stream(query, data, null)) {
				for (List<T> batch = stream.nextBatch(type); batch != null; batch = stream.nextBatch(type)) reading.take(batch, value);
			}
		} else {
			reading.take(Arrays.asList(client.execute(query, data, null, list)), value);
		}
	}
}
