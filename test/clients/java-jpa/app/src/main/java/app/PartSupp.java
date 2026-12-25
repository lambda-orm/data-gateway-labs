package app;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;

@Entity(name = "PartSupps")
@Table(name = "partsupp")
@IdClass(PartSuppId.class)
public class PartSupp {
	@Id
	@Column(name = "ps_partkey")
	public Integer partKey;
	@Id
	@Column(name = "ps_suppkey")
	public Integer suppKey;
	@Column(name = "ps_availqty")
	public Integer availQty;
	@Column(name = "ps_supplycost")
	public BigDecimal supplyCost;
	@Column(name = "ps_comment")
	public String remark;
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "ps_partkey", insertable = false, updatable = false)
	public Part part;
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "ps_suppkey", insertable = false, updatable = false)
	public Supplier supplier;
}
