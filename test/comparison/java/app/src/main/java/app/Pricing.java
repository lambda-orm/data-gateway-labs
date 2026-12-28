package app;

public record Pricing(String returnFlag, String lineStatus, Double sumQty, Double sumBase, Double sumDisc, Double sumCharge,
	Double avgQty, Double avgPrice, Double avgDisc, Long orders) {
}
