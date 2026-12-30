package app;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.EntityTransaction;
import java.util.List;
import java.util.function.Consumer;

/** JPA, the same code for the two providers: each transaction has its own EntityManager, as a request of an application has. */
final class JpaWriter implements Writer {
	private static final String READ = "SELECT o FROM Orders o WHERE o.orderKey >= :from AND o.orderKey < :until";
	private final EntityManagerFactory factory;

	JpaWriter(EntityManagerFactory factory) {
		this.factory = factory;
	}

	private void transaction(Consumer<EntityManager> work) {
		try (EntityManager em = factory.createEntityManager()) {
			EntityTransaction transaction = em.getTransaction();
			transaction.begin();
			try {
				work.accept(em);
				transaction.commit();
			} catch (RuntimeException e) {
				if (transaction.isActive()) transaction.rollback();
				throw e;
			}
		}
	}

	private static List<Order> read(EntityManager em, int count) {
		return em.createQuery(READ, Order.class).setParameter("from", Written.FIRST).setParameter("until", Written.FIRST + count).getResultList();
	}

	private static Order order(EntityManager em, int n, double price) {
		return new Order(Written.key(n), em.getReference(Customer.class, Written.customer(n)), price, Written.DAY);
	}

	private static void persist(EntityManager em, int n, boolean lines) {
		em.persist(order(em, n, Written.price(n)));
		for (int line = 1; lines && line <= Written.LINES; line++) {
			em.persist(new LineItem(Written.key(n), line, Written.linePrice(line), Written.DAY));
		}
	}

	@Override
	public void insert(int n, boolean lines) {
		transaction(em -> persist(em, n, lines));
	}

	@Override
	public void insertAll(int count, boolean lines) {
		transaction(em -> {
			for (int n = 0; n < count; n++) persist(em, n, lines);
		});
	}

	@Override
	public void update(int n) {
		transaction(em -> {
			Order order = em.find(Order.class, Written.key(n));
			order.setTotalPrice(order.getTotalPrice() + 1);
		});
	}

	@Override
	public void updateAll(int count) {
		transaction(em -> read(em, count).forEach(order -> order.setTotalPrice(order.getTotalPrice() + 1)));
	}

	@Override
	public void updateInBulk(int count) {
		transaction(em -> em.createQuery("UPDATE Orders o SET o.totalPrice = o.totalPrice + 1 WHERE o.orderKey >= :from AND o.orderKey < :until")
			.setParameter("from", Written.FIRST).setParameter("until", Written.FIRST + count).executeUpdate());
	}

	@Override
	public void merge(int count) {
		transaction(em -> {
			for (int n = 0; n < count; n++) em.merge(order(em, n, Written.price(n) + 1));
		});
	}

	@Override
	public void deleteAll(int count) {
		transaction(em -> read(em, count).forEach(em::remove));
	}
}
