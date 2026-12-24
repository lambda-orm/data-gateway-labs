package app;

import java.io.Serializable;
import java.util.Objects;

public class LineItemId implements Serializable {
	private static final long serialVersionUID = 1L;
	public Integer orderKey;
	public Integer lineNumber;

	@Override
	public boolean equals(Object o) {
		return o instanceof LineItemId other && Objects.equals(orderKey, other.orderKey) && Objects.equals(lineNumber, other.lineNumber);
	}

	@Override
	public int hashCode() {
		return Objects.hash(orderKey, lineNumber);
	}
}
