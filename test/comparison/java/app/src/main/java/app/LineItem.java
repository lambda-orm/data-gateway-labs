package app;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDate;

@Entity(name = "LineItems")
@Table(name = "lineitem")
@IdClass(LineItemId.class)
public class LineItem {
	@Id
	@Column(name = "l_orderkey")
	private Integer orderKey;
	@Id
	@Column(name = "l_linenumber")
	private Integer lineNumber;
	@Column(name = "l_partkey")
	private Integer partKey;
	@Column(name = "l_suppkey")
	private Integer suppKey;
	@Column(name = "l_quantity")
	private Double quantity;
	@Column(name = "l_extendedprice")
	private Double extendedPrice;
	@Column(name = "l_discount")
	private Double discount;
	@Column(name = "l_tax")
	private Double tax;
	@Column(name = "l_returnflag")
	private String returnFlag;
	@Column(name = "l_linestatus")
	private String lineStatus;
	@Column(name = "l_shipdate")
	private LocalDate shipDate;
	@Column(name = "l_commitdate")
	private LocalDate commitDate;
	@Column(name = "l_receiptdate")
	private LocalDate receiptDate;
	@Column(name = "l_shipinstruct")
	private String shipInstruct;
	@Column(name = "l_shipmode")
	private String shipMode;
	@Column(name = "l_comment")
	private String remark;
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "l_orderkey", insertable = false, updatable = false)
	private Order order;
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "l_partkey", insertable = false, updatable = false)
	private Part part;
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "l_suppkey", insertable = false, updatable = false)
	private Supplier supplier;

	/** the one of JPA */
	protected LineItem() {
	}

	/** A line of the part and the supplier with its number */
	LineItem(Integer orderKey, Integer lineNumber, Double extendedPrice, LocalDate day) {
		this.orderKey = orderKey;
		this.lineNumber = lineNumber;
		this.extendedPrice = extendedPrice;
		partKey = lineNumber;
		suppKey = lineNumber;
		quantity = 1.0;
		discount = 0.05;
		tax = 0.02;
		returnFlag = "N";
		lineStatus = "O";
		shipDate = day;
		commitDate = day;
		receiptDate = day;
		shipInstruct = "NONE";
		shipMode = "MAIL";
		remark = "test";
	}

	public Integer getOrderKey() {
		return orderKey;
	}

	public Integer getLineNumber() {
		return lineNumber;
	}

	public Integer getPartKey() {
		return partKey;
	}

	public Integer getSuppKey() {
		return suppKey;
	}

	public Double getQuantity() {
		return quantity;
	}

	public Double getExtendedPrice() {
		return extendedPrice;
	}

	public Double getDiscount() {
		return discount;
	}

	public Double getTax() {
		return tax;
	}

	public String getReturnFlag() {
		return returnFlag;
	}

	public String getLineStatus() {
		return lineStatus;
	}

	public LocalDate getShipDate() {
		return shipDate;
	}

	public LocalDate getCommitDate() {
		return commitDate;
	}

	public LocalDate getReceiptDate() {
		return receiptDate;
	}

	public String getShipInstruct() {
		return shipInstruct;
	}

	public String getShipMode() {
		return shipMode;
	}

	public String getRemark() {
		return remark;
	}

	public Order getOrder() {
		return order;
	}

	public Part getPart() {
		return part;
	}

	public Supplier getSupplier() {
		return supplier;
	}
}
