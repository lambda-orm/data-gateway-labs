package app;

import com.fasterxml.jackson.databind.JsonNode;

/** One of the three ways to read: the client, the provider of JPA of the gateway, or Hibernate. */
interface Reader extends AutoCloseable {
	/** Runs a query and adds its rows, already objects, to the result. key is the value of :key, when it has one */
	void read(JsonNode query, Integer key, Result result);

	/** The requests to the gateway, or the statements to the database, since the start */
	long trips();

	/** The same way, to write */
	Writer writer();

	@Override
	void close();

	/** What an execution read: its rows and the sum of the values that say that they are the right ones */
	final class Result {
		int rows;
		double checksum;

		void add(double value) {
			rows++;
			checksum += value;
		}
	}
}
