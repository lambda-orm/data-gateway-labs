package app;

import io.github.lambdaorm.gateway.GatewayClient;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/** λORM with its common client: each execute is one transaction of the gateway. */
final class ClientWriter implements Writer {
	private static final String READ = "Orders.filter(p => p.orderKey >= from && p.orderKey < until)";
	private final GatewayClient client;
	private final AtomicLong requests;

	ClientWriter(GatewayClient client, AtomicLong requests) {
		this.client = client;
		this.requests = requests;
	}

	private void execute(String query, Object data) {
		requests.incrementAndGet();
		client.execute(query, data, null);
	}

	private Rows.Order[] read(String query, Map<String, Object> data) {
		requests.incrementAndGet();
		return client.execute(query, data, null, Rows.Order[].class);
	}

	private static Map<String, Object> range(int count) {
		return Map.of("from", Written.FIRST, "until", Written.FIRST + count);
	}

	private static Map<String, Object> order(int n, double price, boolean lines) {
		Map<String, Object> order = new HashMap<>();
		order.put("orderKey", Written.key(n));
		order.put("custKey", Written.customer(n));
		order.put("orderStatus", "O");
		order.put("totalPrice", price);
		order.put("orderDate", Written.DAY.toString());
		order.put("orderPriority", "1-URGENT");
		order.put("clerk", "test");
		order.put("shipPriority", 0);
		order.put("remark", "test");
		if (lines) {
			List<Map<String, Object>> all = new ArrayList<>();
			for (int line = 1; line <= Written.LINES; line++) all.add(line(line));
			order.put("lineItems", all);
		}
		return order;
	}

	private static Map<String, Object> line(int number) {
		Map<String, Object> line = new HashMap<>();
		line.put("lineNumber", number);
		line.put("partKey", number);
		line.put("suppKey", number);
		line.put("quantity", 1);
		line.put("extendedPrice", Written.linePrice(number));
		line.put("discount", 0.05);
		line.put("tax", 0.02);
		line.put("returnFlag", "N");
		line.put("lineStatus", "O");
		line.put("shipDate", Written.DAY.toString());
		line.put("commitDate", Written.DAY.toString());
		line.put("receiptDate", Written.DAY.toString());
		line.put("shipInstruct", "NONE");
		line.put("shipMode", "MAIL");
		line.put("remark", "test");
		return line;
	}

	private static Map<String, Object> changed(Rows.Order read) {
		Map<String, Object> order = new HashMap<>();
		order.put("orderKey", read.orderKey);
		order.put("custKey", read.custKey);
		order.put("orderStatus", read.orderStatus);
		order.put("totalPrice", read.totalPrice + 1);
		order.put("orderDate", read.orderDate.toString());
		order.put("orderPriority", read.orderPriority);
		order.put("clerk", read.clerk);
		order.put("shipPriority", read.shipPriority);
		order.put("remark", read.remark);
		return order;
	}

	@Override
	public void insert(int n, boolean lines) {
		execute(lines ? "Orders.insert().include(p => p.lineItems)" : "Orders.insert()", order(n, Written.price(n), lines));
	}

	@Override
	public void insertAll(int count, boolean lines) {
		List<Map<String, Object>> orders = new ArrayList<>();
		for (int n = 0; n < count; n++) orders.add(order(n, Written.price(n), lines));
		execute(lines ? "Orders.bulkInsert().include(p => p.lineItems)" : "Orders.bulkInsert()", orders);
	}

	@Override
	public void update(int n) {
		Rows.Order order = read("Orders.filter(p => p.orderKey == key)", Map.of("key", Written.key(n)))[0];
		execute("Orders.update(p => ({ totalPrice: price })).filter(p => p.orderKey == key)",
			Map.of("key", order.orderKey, "price", order.totalPrice + 1));
	}

	@Override
	public void updateAll(int count) {
		List<Map<String, Object>> orders = new ArrayList<>();
		for (Rows.Order order : read(READ, range(count))) orders.add(changed(order));
		execute("Orders.bulkMerge()", orders);
	}

	@Override
	public void updateInBulk(int count) {
		execute("Orders.updateAll(p => ({ totalPrice: p.totalPrice + 1 })).filter(p => p.orderKey >= from && p.orderKey < until)", range(count));
	}

	@Override
	public void merge(int count) {
		List<Map<String, Object>> orders = new ArrayList<>();
		for (int n = 0; n < count; n++) orders.add(order(n, Written.price(n) + 1, false));
		execute("Orders.bulkMerge()", orders);
	}

	@Override
	public void deleteAll(int count) {
		List<Integer> keys = new ArrayList<>();
		for (Rows.Order order : read(READ, range(count))) keys.add(order.orderKey);
		execute("Orders.delete().filter(p => in(p.orderKey, keys))", Map.of("keys", keys));
	}
}
