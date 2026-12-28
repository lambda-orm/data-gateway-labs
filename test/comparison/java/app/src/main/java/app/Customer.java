package app;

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
	private Integer custKey;
	@Column(name = "c_name")
	private String name;
	@Column(name = "c_address")
	private String address;
	@Column(name = "c_nationkey")
	private Integer nationKey;
	@Column(name = "c_phone")
	private String phone;
	@Column(name = "c_acctbal")
	private Double acctBal;
	@Column(name = "c_mktsegment")
	private String mktSegment;
	@Column(name = "c_comment")
	private String remark;
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "c_nationkey", insertable = false, updatable = false)
	private Nation nation;
	@OneToMany(mappedBy = "customer", fetch = FetchType.LAZY)
	private List<Order> orders = new ArrayList<>();

	public Integer getCustKey() {
		return custKey;
	}

	public String getName() {
		return name;
	}

	public String getAddress() {
		return address;
	}

	public Integer getNationKey() {
		return nationKey;
	}

	public String getPhone() {
		return phone;
	}

	public Double getAcctBal() {
		return acctBal;
	}

	public String getMktSegment() {
		return mktSegment;
	}

	public String getRemark() {
		return remark;
	}

	public Nation getNation() {
		return nation;
	}

	public List<Order> getOrders() {
		return orders;
	}
}
