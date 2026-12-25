package app.tree;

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
	public Integer orderKey;
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "o_custkey")
	public Customer customer;
	@Column(name = "o_orderstatus")
	public String orderStatus;
	@Column(name = "o_totalprice")
	public Double totalPrice;
	@Column(name = "o_orderdate")
	public LocalDate orderDate;
	@Column(name = "o_orderpriority")
	public String orderPriority;
	@Column(name = "o_clerk")
	public String clerk;
	@Column(name = "o_shippriority")
	public Integer shipPriority;
	@Column(name = "o_comment")
	public String remark;
	@OneToMany(mappedBy = "order", fetch = FetchType.LAZY)
	public List<LineItem> lineItems = new ArrayList<>();
}
