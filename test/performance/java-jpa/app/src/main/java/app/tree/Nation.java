package app.tree;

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
	public Integer nationKey;
	@Column(name = "n_name")
	public String name;
	@Column(name = "n_regionkey")
	public Integer regionKey;
	@Column(name = "n_comment")
	public String remark;
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "n_regionkey", insertable = false, updatable = false)
	public Region region;
}
