package app;

import java.io.Serializable;
import java.util.Objects;

public class PartSuppId implements Serializable {
	private static final long serialVersionUID = 1L;
	public Integer partKey;
	public Integer suppKey;

	@Override
	public boolean equals(Object o) {
		return o instanceof PartSuppId other && Objects.equals(partKey, other.partKey) && Objects.equals(suppKey, other.suppKey);
	}

	@Override
	public int hashCode() {
		return Objects.hash(partKey, suppKey);
	}
}
