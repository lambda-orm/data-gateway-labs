package app;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.github.lambdaorm.gateway.GatewayException;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.function.ToDoubleFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** What the client and JPA share: the case, its executions and what is written of them. */
final class Bench {
	private static final Path RAW = Path.of("/results/raw");
	private static final ObjectMapper JSON = new ObjectMapper();

	/** An execution: the rows it reads, a batch at a time */
	static final class Reading {
		private final long start = System.nanoTime();
		private Double first;
		private int rows;
		private double checksum;

		<T> void take(List<T> batch, ToDoubleFunction<T> value) {
			if (first == null) first = millis(start);
			rows += batch.size();
			for (T row : batch) checksum += value.applyAsDouble(row);
		}
	}

	interface Execution {
		void run(JsonNode test, Reading reading);
	}

	private Bench() {
	}

	static double millis(long start) {
		return (System.nanoTime() - start) / 1e6;
	}

	static void run(Execution execution) throws IOException {
		String id = System.getenv("CASE");
		JsonNode test = null;
		for (JsonNode c : JSON.readTree(new File(RAW + "/cases.json"))) if (c.get("id").asText().equals(id)) test = c;
		long start = System.nanoTime();
		ObjectNode line = execute(test, execution); // the warm-up
		for (int run = 1; run <= test.get("repeat").asInt(); run++) {
			if (!line.hasNonNull("error")) line = execute(test, execution);
			write(line.put("id", id).put("run", run));
			if (line.hasNonNull("error")) break;
		}
		write(JSON.createObjectNode().put("id", id).put("end", true).put("workMs", millis(start))
			.put("peakKb", number("/proc/self/status", "VmHWM:\\s+(\\d+)"))
			.put("cpuMs", number("/sys/fs/cgroup/cpu.stat", "usage_usec (\\d+)") / 1000));
	}

	private static ObjectNode execute(JsonNode test, Execution execution) {
		ObjectNode line = JSON.createObjectNode().putNull("error");
		Reading reading = new Reading();
		try {
			execution.run(test, reading);
		} catch (GatewayException e) {
			line.putObject("error").put("code", e.code().text()).put("message", e.getMessage());
		} catch (RuntimeException e) {
			line.putObject("error").put("code", "unknown").put("message", e.toString());
		}
		return line.put("ms", millis(reading.start)).put("firstMs", reading.first).put("rows", reading.rows)
			.put("checksum", reading.checksum);
	}

	private static void write(ObjectNode line) throws IOException {
		Files.writeString(RAW.resolve("results.jsonl"), line + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
	}

	private static double number(String path, String pattern) throws IOException {
		Matcher matcher = Pattern.compile(pattern).matcher(Files.readString(Path.of(path)));
		if (!matcher.find()) throw new IllegalStateException(path);
		return Double.parseDouble(matcher.group(1));
	}
}
