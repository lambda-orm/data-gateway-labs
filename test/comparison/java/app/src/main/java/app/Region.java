package app;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity(name = "Regions")
@Table(name = "region")
public class Region {
	@Id
	@Column(name = "r_regionkey")
	private Integer regionKey;
	@Column(name = "r_name")
	private String name;
	@Column(name = "r_comment")
	private String remark;

	public Integer getRegionKey() {
		return regionKey;
	}

	public String getName() {
		return name;
	}

	public String getRemark() {
		return remark;
	}
}
