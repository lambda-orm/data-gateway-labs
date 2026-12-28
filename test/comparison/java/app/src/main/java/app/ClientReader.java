package app;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.lambdaorm.gateway.GatewayClient;
import io.github.lambdaorm.gateway.GatewayOptions;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.ToDoubleFunction;

/** λORM with its common client: the query of λORM, read into plain objects. */
final class ClientReader implements Reader {
	private static final ObjectMapper JSON = new ObjectMapper();
	private final AtomicLong requests = new AtomicLong();
	private final GatewayClient client = GatewayClient.connect(System.getenv("DATA_GATEWAY_URL"),
		GatewayOptions.builder().apiKey(System.getenv("DATA_GATEWAY_API_KEY")).timeout(Duration.ofMinutes(10)).build());

	@Override
	public void read(JsonNode query, Integer key, Result result) {
		switch (query.get("shape").asText()) {
			case "line" -> rows(query, key, result, Rows.LineItem[].class, l -> l.extendedPrice);
			case "stream" -> stream(query, result);
			case "price" -> rows(query, key, result, LinePrice[].class, LinePrice::extendedPrice);
			case "find", "order" -> rows(query, key, result, Rows.Order[].class, o -> o.totalPrice);
			case "orderCustomer" -> rows(query, key, result, Rows.Order[].class, o -> o.totalPrice + o.customer.acctBal);
			case "orderLines" -> rows(query, key, result, Rows.Order[].class, o -> o.totalPrice + total(o.lineItems, l -> l.extendedPrice));
			case "orderFull" -> rows(query, key, result, Rows.Order[].class,
				o -> o.totalPrice + o.customer.acctBal + total(o.lineItems, l -> l.extendedPrice));
			case "chain" -> rows(query, key, result, Rows.LineItem[].class,
				l -> l.extendedPrice + l.order.totalPrice + l.order.customer.acctBal + l.order.customer.nation.region.regionKey
					+ l.part.retailPrice + l.supplier.acctBal + l.supplier.nation.region.regionKey);
			case "tree" -> rows(query, key, result, Rows.Customer[].class,
				c -> c.acctBal + c.nation.region.regionKey + total(c.orders, o -> o.totalPrice
					+ total(o.lineItems, l -> l.extendedPrice + l.part.retailPrice + l.supplier.acctBal)));
			case "deep" -> rows(query, key, result, Rows.Supplier[].class,
				s -> s.acctBal + total(s.lineItems, l -> l.extendedPrice + l.part.retailPrice + l.order.totalPrice
					+ l.order.customer.acctBal + l.order.customer.nation.region.regionKey));
			case "detail" -> rows(query, key, result, LineDetail[].class, LineDetail::extendedPrice);
			case "top" -> rows(query, key, result, TopOrder[].class, TopOrder::revenue);
			case "pricing" -> rows(query, key, result, Pricing[].class, Pricing::sumCharge);
			case "nation" -> rows(query, key, result, NationTotal[].class, n -> n.total() + n.lines());
			case "customerTotal" -> rows(query, key, result, CustomerTotal[].class, c -> c.total() + c.orders());
			case "status" -> rows(query, key, result, StatusTotal[].class, s -> s.total() + s.orders());
			case "partLine" -> rows(query, key, result, PartLine[].class, PartLine::extendedPrice);
			default -> throw new IllegalArgumentException(query.get("shape").asText());
		}
	}

	private static <T> double total(List<T> rows, ToDoubleFunction<T> value) {
		double sum = 0;
		for (T row : rows) sum += value.applyAsDouble(row);
		return sum;
	}

	private <T> void rows(JsonNode query, Integer key, Result result, Class<T[]> type, ToDoubleFunction<T> value) {
		requests.incrementAndGet();
		for (T row : client.execute(query.get("query").asText(), data(query, key), null, type)) result.add(value.applyAsDouble(row));
	}

	private void stream(JsonNode query, Result result) {
		requests.incrementAndGet();
		try (var stream = client.stream(query.get("query").asText(), data(query, null), null)) {
			for (var batch = stream.nextBatch(Rows.LineItem.class); batch != null; batch = stream.nextBatch(Rows.LineItem.class)) {
				for (Rows.LineItem line : batch) result.add(line.extendedPrice);
			}
		}
	}

	private static JsonNode data(JsonNode query, Integer key) {
		ObjectNode data = query.has("data") ? query.get("data").deepCopy() : JSON.createObjectNode();
		return key == null ? data : data.put("key", key);
	}

	@Override
	public Writer writer() {
		return new ClientWriter(client, requests);
	}

	@Override
	public long trips() {
		return requests.get();
	}

	@Override
	public void close() {
		client.close();
	}
}
