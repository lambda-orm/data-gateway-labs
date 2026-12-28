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

@Entity(name = "Suppliers")
@Table(name = "supplier")
public class Supplier {
	@Id
	@Column(name = "s_suppkey")
	private Integer suppKey;
	@Column(name = "s_name")
	private String name;
	@Column(name = "s_address")
	private String address;
	@Column(name = "s_nationkey")
	private Integer nationKey;
	@Column(name = "s_phone")
	private String phone;
	@Column(name = "s_acctbal")
	private Double acctBal;
	@Column(name = "s_comment")
	private String remark;
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "s_nationkey", insertable = false, updatable = false)
	private Nation nation;
	@OneToMany(mappedBy = "supplier", fetch = FetchType.LAZY)
	private List<LineItem> lineItems = new ArrayList<>();

	public Integer getSuppKey() {
		return suppKey;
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

	public String getRemark() {
		return remark;
	}

	public Nation getNation() {
		return nation;
	}

	public List<LineItem> getLineItems() {
		return lineItems;
	}
}
