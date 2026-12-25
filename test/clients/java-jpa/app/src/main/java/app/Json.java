package app;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.persistence.Column;
import jakarta.persistence.Tuple;
import jakarta.persistence.TupleElement;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Between the JSON of the cases and what an application of JPA has: entities, tuples and values of Java. */
final class Json {
	static final ObjectMapper MAPPER = new ObjectMapper();

	private Json() {
	}

	/** An entity with the values of a row; its lines are added as an application does: both sides of the relation */
	static <T> T entity(Class<T> type, JsonNode row) {
		try {
			T entity = type.getConstructor().newInstance();
			for (Field field : type.getFields()) {
				if (row.hasNonNull(field.getName()) && field.isAnnotationPresent(Column.class))
					field.set(entity, value(field.getType(), row.get(field.getName())));
			}
			if (entity instanceof Order order) {
				for (JsonNode item : row.path("lineItems")) {
					LineItem line = entity(LineItem.class, item);
					line.orderKey = order.orderKey;
					line.order = order;
					order.lineItems.add(line);
				}
			}
			return entity;
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	static Object value(Class<?> type, JsonNode value) {
		if (type == LocalDate.class) return LocalDate.parse(value.asText());
		if (type == BigDecimal.class) return new BigDecimal(value.asText());
		return type == Integer.class ? (Object) value.asInt() : value.asText();
	}

	/** What a query returned: an entity, whole or only what read names, or a tuple by its aliases */
	static JsonNode of(Object value, JsonNode read) {
		if (value == null) return JsonNodeFactory.instance.nullNode();
		if (value instanceof List<?> list) {
			ArrayNode array = MAPPER.createArrayNode();
			for (Object item : list) array.add(of(item, read));
			return array;
		}
		if (value instanceof LocalDate) return MAPPER.valueToTree(value.toString());
		if (value instanceof Number || value instanceof String) return MAPPER.valueToTree(value);
		ObjectNode object = MAPPER.createObjectNode();
		if (value instanceof Tuple tuple) {
			// an alias can't be a reserved word of JPQL: key_ is key
			for (TupleElement<?> element : tuple.getElements())
				object.set(element.getAlias().replaceFirst("_$", ""), of(tuple.get(element.getAlias()), null));
			return object;
		}
		try {
			for (Field field : value.getClass().getFields()) {
				if (read == null ? field.isAnnotationPresent(Column.class) : read.has(field.getName()))
					object.set(field.getName(), of(field.get(value), read == null ? null : read.get(field.getName())));
			}
		} catch (IllegalAccessException e) {
			throw new IllegalStateException(e);
		}
		return object;
	}
}
