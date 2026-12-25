package app;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;

@Entity(name = "Suppliers")
@Table(name = "supplier")
public class Supplier {
	@Id
	@Column(name = "s_suppkey")
	public Integer suppKey;
	@Column(name = "s_name")
	public String name;
	@Column(name = "s_address")
	public String address;
	@Column(name = "s_nationkey")
	public Integer nationKey;
	@Column(name = "s_phone")
	public String phone;
	@Column(name = "s_acctbal")
	public BigDecimal acctBal;
	@Column(name = "s_comment")
	public String remark;
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "s_nationkey", insertable = false, updatable = false)
	public Nation nation;
}
