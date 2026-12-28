package app;

import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.fasterxml.jackson.datatype.jsr310.deser.LocalDateDeserializer;
import java.time.LocalDate;
import java.util.List;

/**
 * The classes the client reads its rows into: the columns and the relations of the entities, without JPA. The ones of
 * the rows with only some columns are the records that JPQL uses too. The client does not read a LocalDate by itself: the
 * annotation says how, so that the three read the same types.
 */
final class Rows {
	private Rows() {
	}

	static class LineItem {
		public Integer orderKey;
		public Integer partKey;
		public Integer suppKey;
		public Integer lineNumber;
		public Double quantity;
		public Double extendedPrice;
		public Double discount;
		public Double tax;
		public String returnFlag;
		public String lineStatus;
		@JsonDeserialize(using = LocalDateDeserializer.class)
		public LocalDate shipDate;
		@JsonDeserialize(using = LocalDateDeserializer.class)
		public LocalDate commitDate;
		@JsonDeserialize(using = LocalDateDeserializer.class)
		public LocalDate receiptDate;
		public String shipInstruct;
		public String shipMode;
		public String remark;
		public Order order;
		public Part part;
		public Supplier supplier;
	}

	static class Order {
		public Integer orderKey;
		public Integer custKey;
		public String orderStatus;
		public Double totalPrice;
		@JsonDeserialize(using = LocalDateDeserializer.class)
		public LocalDate orderDate;
		public String orderPriority;
		public String clerk;
		public Integer shipPriority;
		public String remark;
		public Customer customer;
		public List<LineItem> lineItems = List.of();
	}

	static class Customer {
		public Integer custKey;
		public String name;
		public String address;
		public Integer nationKey;
		public String phone;
		public Double acctBal;
		public String mktSegment;
		public String remark;
		public Nation nation;
		public List<Order> orders = List.of();
	}

	static class Nation {
		public Integer nationKey;
		public String name;
		public Integer regionKey;
		public String remark;
		public Region region;
	}

	static class Region {
		public Integer regionKey;
		public String name;
		public String remark;
	}

	static class Part {
		public Integer partKey;
		public String name;
		public String mfgr;
		public String brand;
		public String type;
		public Integer partSize;
		public String container;
		public Double retailPrice;
		public String remark;
	}

	static class Supplier {
		public Integer suppKey;
		public String name;
		public String address;
		public Integer nationKey;
		public String phone;
		public Double acctBal;
		public String remark;
		public Nation nation;
		public List<LineItem> lineItems = List.of();
	}
}
