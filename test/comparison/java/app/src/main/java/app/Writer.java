package app;

import java.time.LocalDate;

/** One of the three ways to write. The orders are the n first ones of {@link Written}, and each call says if it is one transaction. */
interface Writer {
	/** One new order, with its lines or without them, in its own transaction */
	void insert(int n, boolean lines);

	/** The first count orders, with their lines or without them, in one transaction */
	void insertAll(int count, boolean lines);

	/** Reads an order, changes its price and saves it, in its own transaction */
	void update(int n);

	/** Reads the first count orders, changes the price of each one and saves them, in one transaction */
	void updateAll(int count);

	/** Changes the price of the first count orders with one statement */
	void updateInBulk(int count);

	/** Saves count orders that come from outside, already changed, without knowing if they are in the database */
	void merge(int count);

	/** Reads the first count orders and deletes them, in one transaction */
	void deleteAll(int count);

	/** The values of the orders that are written: the same for the three */
	final class Written {
		/** the keys of TPC-H end before it: 6 000 000 for each scale factor */
		static final int FIRST = 100_000_000;
		static final int LINES = 4;
		static final LocalDate DAY = LocalDate.of(1998, 1, 1);

		private Written() {
		}

		static int key(int n) {
			return FIRST + n;
		}

		static int customer(int n) {
			return n % 1000 + 1;
		}

		static double price(int n) {
			return 1000 + n;
		}

		static double linePrice(int line) {
			return 100 + line;
		}
	}
}
