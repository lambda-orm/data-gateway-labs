package app;

import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.fasterxml.jackson.datatype.jsr310.deser.LocalDateDeserializer;
import java.time.LocalDate;

public record LineDetail(Integer orderKey, Integer lineNumber,
	@JsonDeserialize(using = LocalDateDeserializer.class) LocalDate orderDate, String customer, String nation, String part, String supplier, Double extendedPrice) {
}
