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
		public List<LineItem> lineItems;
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
