package app;

import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.fasterxml.jackson.datatype.jsr310.deser.LocalDateDeserializer;
import java.time.LocalDate;

public record TopOrder(Integer orderKey,
	@JsonDeserialize(using = LocalDateDeserializer.class) LocalDate orderDate, Integer shipPriority, Double revenue) {
}
