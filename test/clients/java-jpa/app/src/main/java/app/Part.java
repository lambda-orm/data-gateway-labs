package app;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;

@Entity(name = "Parts")
@Table(name = "part")
public class Part {
	@Id
	@Column(name = "p_partkey")
	public Integer partKey;
	@Column(name = "p_name")
	public String name;
	@Column(name = "p_mfgr")
	public String mfgr;
	@Column(name = "p_brand")
	public String brand;
	@Column(name = "p_type")
	public String type;
	@Column(name = "p_size")
	public Integer partSize;
	@Column(name = "p_container")
	public String container;
	@Column(name = "p_retailprice")
	public BigDecimal retailPrice;
	@Column(name = "p_comment")
	public String remark;
}
