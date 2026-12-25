package app.tree;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity(name = "Regions")
@Table(name = "region")
public class Region {
	@Id
	@Column(name = "r_regionkey")
	public Integer regionKey;
	@Column(name = "r_name")
	public String name;
	@Column(name = "r_comment")
	public String remark;
}
