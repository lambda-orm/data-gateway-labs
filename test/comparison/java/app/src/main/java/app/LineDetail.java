package app;

import java.time.LocalDate;

public record LineDetail(Integer orderKey, Integer lineNumber,
	LocalDate orderDate, String customer, String nation, String part, String supplier, Double extendedPrice) {
}
