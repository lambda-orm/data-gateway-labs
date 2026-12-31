package app;

import java.time.LocalDate;

public record TopOrder(Integer orderKey,
	LocalDate orderDate, Integer shipPriority, Double revenue) {
}
