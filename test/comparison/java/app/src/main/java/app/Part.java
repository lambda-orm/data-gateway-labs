package app;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity(name = "Parts")
@Table(name = "part")
public class Part {
	@Id
	@Column(name = "p_partkey")
	private Integer partKey;
	@Column(name = "p_name")
	private String name;
	@Column(name = "p_mfgr")
	private String mfgr;
	@Column(name = "p_brand")
	private String brand;
	@Column(name = "p_type")
	private String type;
	@Column(name = "p_size")
	private Integer partSize;
	@Column(name = "p_container")
	private String container;
	@Column(name = "p_retailprice")
	private Double retailPrice;
	@Column(name = "p_comment")
	private String remark;

	public Integer getPartKey() {
		return partKey;
	}

	public String getName() {
		return name;
	}

	public String getMfgr() {
		return mfgr;
	}

	public String getBrand() {
		return brand;
	}

	public String getType() {
		return type;
	}

	public Integer getPartSize() {
		return partSize;
	}

	public String getContainer() {
		return container;
	}

	public Double getRetailPrice() {
		return retailPrice;
	}

	public String getRemark() {
		return remark;
	}
}
