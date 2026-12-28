package app;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Entity(name = "Orders")
@Table(name = "orders")
public class Order {
	@Id
	@Column(name = "o_orderkey")
	private Integer orderKey;
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "o_custkey")
	private Customer customer;
	@Column(name = "o_orderstatus")
	private String orderStatus;
	@Column(name = "o_totalprice")
	private Double totalPrice;
	@Column(name = "o_orderdate")
	private LocalDate orderDate;
	@Column(name = "o_orderpriority")
	private String orderPriority;
	@Column(name = "o_clerk")
	private String clerk;
	@Column(name = "o_shippriority")
	private Integer shipPriority;
	@Column(name = "o_comment")
	private String remark;
	@OneToMany(mappedBy = "order", fetch = FetchType.LAZY)
	private List<LineItem> lineItems = new ArrayList<>();

	/** the one of JPA */
	protected Order() {
	}

	Order(Integer orderKey, Customer customer, Double totalPrice, LocalDate orderDate) {
		this.orderKey = orderKey;
		this.customer = customer;
		this.totalPrice = totalPrice;
		this.orderDate = orderDate;
		orderStatus = "O";
		orderPriority = "1-URGENT";
		clerk = "test";
		shipPriority = 0;
		remark = "test";
	}

	public Integer getOrderKey() {
		return orderKey;
	}

	public Customer getCustomer() {
		return customer;
	}

	public String getOrderStatus() {
		return orderStatus;
	}

	public Double getTotalPrice() {
		return totalPrice;
	}

	public void setTotalPrice(Double totalPrice) {
		this.totalPrice = totalPrice;
	}

	public LocalDate getOrderDate() {
		return orderDate;
	}

	public String getOrderPriority() {
		return orderPriority;
	}

	public String getClerk() {
		return clerk;
	}

	public Integer getShipPriority() {
		return shipPriority;
	}

	public String getRemark() {
		return remark;
	}

	public List<LineItem> getLineItems() {
		return lineItems;
	}
}
