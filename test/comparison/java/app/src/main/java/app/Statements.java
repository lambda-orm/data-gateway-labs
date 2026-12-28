package app;

import java.util.concurrent.atomic.AtomicLong;
import org.hibernate.resource.jdbc.spi.StatementInspector;

/** Counts the statements that Hibernate sends to the database. */
public final class Statements implements StatementInspector {
	private static final long serialVersionUID = 1L;
	static final AtomicLong COUNT = new AtomicLong();

	@Override
	public String inspect(String sql) {
		COUNT.incrementAndGet();
		return sql;
	}
}
