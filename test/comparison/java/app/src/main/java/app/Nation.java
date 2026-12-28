package app;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity(name = "Nations")
@Table(name = "nation")
public class Nation {
	@Id
	@Column(name = "n_nationkey")
	private Integer nationKey;
	@Column(name = "n_name")
	private String name;
	@Column(name = "n_regionkey")
	private Integer regionKey;
	@Column(name = "n_comment")
	private String remark;
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "n_regionkey", insertable = false, updatable = false)
	private Region region;

	public Integer getNationKey() {
		return nationKey;
	}

	public String getName() {
		return name;
	}

	public Integer getRegionKey() {
		return regionKey;
	}

	public String getRemark() {
		return remark;
	}

	public Region getRegion() {
		return region;
	}
}
