package app.tree;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.List;

@Entity(name = "Customers")
@Table(name = "customer")
public class Customer {
	@Id
	@Column(name = "c_custkey")
	public Integer custKey;
	@Column(name = "c_name")
	public String name;
	@Column(name = "c_address")
	public String address;
	@Column(name = "c_nationkey")
	public Integer nationKey;
	@Column(name = "c_phone")
	public String phone;
	@Column(name = "c_acctbal")
	public Double acctBal;
	@Column(name = "c_mktsegment")
	public String mktSegment;
	@Column(name = "c_comment")
	public String remark;
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "c_nationkey", insertable = false, updatable = false)
	public Nation nation;
	@OneToMany(mappedBy = "customer", fetch = FetchType.LAZY)
	public List<Order> orders = new ArrayList<>();
}
