package app;

import java.util.Date;
import java.util.List;

/** The types the rows are read into, with the date of the JDK that the client reads by itself. */
final class Model {
	private Model() {
	}

	static class LineItem {
		public int orderKey;
		public int partKey;
		public int suppKey;
		public int lineNumber;
		public double quantity;
		public double extendedPrice;
		public double discount;
		public double tax;
		public String returnFlag;
		public String lineStatus;
		public Date shipDate;
		public Date commitDate;
		public Date receiptDate;
		public String shipInstruct;
		public String shipMode;
		public String remark;
		public Order order;
		public Part part;
		public Supplier supplier;
	}

	static class LinePrice {
		public int orderKey;
		public int lineNumber;
		public double extendedPrice;
	}

	static class Customer {
		public int custKey;
		public String name;
		public String address;
		public int nationKey;
		public String phone;
		public double acctBal;
		public String mktSegment;
		public String remark;
		public Nation nation;
		public List<Order> orders = List.of();
	}

	static class Order {
		public int orderKey;
		public int custKey;
		public String orderStatus;
		public double totalPrice;
		public Date orderDate;
		public String orderPriority;
		public String clerk;
		public int shipPriority;
		public String remark;
		public Customer customer;
		public List<LineItem> lineItems = List.of();
	}

	static class Region {
		public int regionKey;
		public String name;
		public String remark;
	}

	static class Nation {
		public int nationKey;
		public String name;
		public int regionKey;
		public String remark;
		public Region region;
	}

	static class Part {
		public int partKey;
		public String name;
		public String mfgr;
		public String brand;
		public String type;
		public int partSize;
		public String container;
		public double retailPrice;
		public String remark;
	}

	static class Supplier {
		public int suppKey;
		public String name;
		public String address;
		public int nationKey;
		public String phone;
		public double acctBal;
		public String remark;
		public Nation nation;
	}

	// the rows with only some columns, or with the totals of a relation: a relation without rows stays empty
	static class Named {
		public String name;
		public Named region;
	}

	static class Group {
		public String name;
		public int lines;
		public double total;
	}

	static class BriefLine {
		public double quantity;
		public double extendedPrice;
		public Named part;
		public Named supplier;
	}

	static class BriefOrder {
		public Date orderDate;
		public double totalPrice;
		public List<BriefLine> lineItems = List.of();
	}

	static class BriefCustomer {
		public String name;
		public double acctBal;
		public Named nation;
		public List<BriefOrder> orders = List.of();
	}

	static class YearTotal {
		public int year;
		public int orders;
		public double total;
	}

	static class CustomerYears {
		public int custKey;
		public String name;
		public List<YearTotal> orders = List.of();
	}

	static class OrderModes {
		public int orderKey;
		public double totalPrice;
		public List<Group> lineItems = List.of();
	}

	static class CustomerModes {
		public int custKey;
		public String name;
		public List<OrderModes> orders = List.of();
	}

	static class SupplierBrands {
		public int suppKey;
		public String name;
		public Named nation;
		public List<Group> lineItems = List.of();
	}

	static class NationTotals {
		public String name;
		public List<Group> customers = List.of();
		public List<Group> suppliers = List.of();
	}

	static class RegionTotals {
		public String name;
		public List<NationTotals> nations = List.of();
	}

	static class Pricing {
		public String returnFlag;
		public String lineStatus;
		public double sumQty;
		public double sumBase;
		public double sumDisc;
		public double sumCharge;
		public double avgQty;
		public double avgPrice;
		public double avgDisc;
		public int orders;
	}
}
