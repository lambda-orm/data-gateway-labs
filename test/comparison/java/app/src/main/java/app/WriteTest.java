package app;

import com.fasterxml.jackson.databind.JsonNode;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * A case of writes. What is not measured goes straight to the database, the same for the three: the rows that must be there
 * before (`given`), and the ones that are there at the end, whose number and sum say if it wrote well.
 */
final class WriteTest implements AutoCloseable {
	private static final int FIRST = Writer.Written.FIRST;
	private final JsonNode test;
	private final Writer writer;
	private final Connection database;
	private final ExecutorService pool;

	WriteTest(JsonNode test, Writer writer) throws SQLException {
		this.test = test;
		this.writer = writer;
		database = DriverManager.getConnection(System.getenv("DATABASE_URL"), "lab", "lab");
		pool = test.has("threads") ? Executors.newFixedThreadPool(test.get("threads").asInt()) : null;
	}

	/** Leaves only the rows that the case needs */
	void before() throws SQLException {
		clean();
		if (!test.has("given")) return;
		try (Statement sql = database.createStatement()) {
			sql.execute("insert into orders (o_orderkey, o_custkey, o_orderstatus, o_totalprice, o_orderdate, o_orderpriority, o_clerk, o_shippriority, o_comment) "
				+ "select " + FIRST + " + n, n % 1000 + 1, 'O', 1000 + n, '1998-01-01', '1-URGENT', 'test', 0, 'test' "
				+ "from generate_series(0, " + (test.get("given").asInt() - 1) + ") n");
		}
	}

	private void clean() throws SQLException {
		try (Statement sql = database.createStatement()) {
			sql.execute("delete from lineitem where l_orderkey >= " + FIRST);
			sql.execute("delete from orders where o_orderkey >= " + FIRST);
		}
	}

	/** What is measured */
	void run() throws Exception {
		int count = test.get("count").asInt();
		switch (test.get("shape").asText()) {
			case "insert" -> each(count, n -> writer.insert(n, false));
			case "insertTree" -> each(count, n -> writer.insert(n, true));
			case "insertAll" -> writer.insertAll(count, false);
			case "insertAllTree" -> writer.insertAll(count, true);
			case "update" -> each(count, writer::update);
			case "updateAll" -> writer.updateAll(count);
			case "updateInBulk" -> writer.updateInBulk(count);
			case "merge" -> writer.merge(count);
			case "deleteAll" -> writer.deleteAll(count);
			default -> throw new IllegalArgumentException(test.get("shape").asText());
		}
	}

	private interface One {
		void write(int n);
	}

	/** One after the other, or shared by the threads of the case */
	private void each(int count, One one) throws Exception {
		if (pool == null) {
			for (int n = 0; n < count; n++) one.write(n);
			return;
		}
		int threads = test.get("threads").asInt();
		List<Callable<Void>> workers = new ArrayList<>();
		for (int t = 0; t < threads; t++) {
			int first = t;
			workers.add(() -> {
				for (int n = first; n < count; n += threads) one.write(n);
				return null;
			});
		}
		for (Future<Void> worker : pool.invokeAll(workers)) worker.get();
	}

	/** The rows that the case left, and the sum of their prices */
	Reader.Result after() throws SQLException {
		Reader.Result result = new Reader.Result();
		try (Statement sql = database.createStatement();
			ResultSet row = sql.executeQuery("select count(*), coalesce(sum(price), 0) from ("
				+ "select o_totalprice as price from orders where o_orderkey >= " + FIRST
				+ " union all select l_extendedprice from lineitem where l_orderkey >= " + FIRST + ") t")) {
			row.next();
			result.rows = row.getInt(1);
			result.checksum = row.getDouble(2);
		}
		return result;
	}

	@Override
	public void close() throws SQLException {
		if (pool != null) pool.shutdownNow();
		clean();
		database.close();
	}
}
