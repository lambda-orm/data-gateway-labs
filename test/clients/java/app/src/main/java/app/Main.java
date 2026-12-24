package app;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.github.lambdaorm.gateway.GatewayClient;
import io.github.lambdaorm.gateway.GatewayException;
import io.github.lambdaorm.gateway.GatewayOptions;
import io.github.lambdaorm.gateway.QueryOptions;
import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;

/**
 * Runs the cases of raw/cases.json with the client of Java: one line of results.jsonl per execution. It does not decide
 * whether a result is right: that is the step report.
 */
public final class Main {
	private static final String RAW = "/results/raw";
	private static final ObjectMapper JSON = new ObjectMapper();

	private final GatewayClient client;
	private final PrintWriter results;

	private Main(GatewayClient client, PrintWriter results) {
		this.client = client;
		this.results = results;
	}

	public static void main(String[] args) throws IOException {
		JsonNode cases = JSON.readTree(new File(RAW + "/cases.json"));
		GatewayOptions options = GatewayOptions.builder().apiKey(System.getenv("DATA_GATEWAY_API_KEY"))
			.timeout(Duration.ofMinutes(1)).build();
		try (GatewayClient client = GatewayClient.connect(System.getenv("DATA_GATEWAY_URL"), options);
			PrintWriter results = new PrintWriter(RAW + "/results.jsonl", StandardCharsets.UTF_8)) {
			Main main = new Main(client, results);
			int number = 0;
			for (JsonNode test : cases) {
				main.run(test);
				System.out.printf("[%d/%d] %s%n", ++number, cases.size(), test.get("id").asText());
			}
		}
	}

	private void run(JsonNode test) {
		if (steps(test, "setup")) {
			int repeat = test.path("repeat").asInt(1);
			// the warm-up doesn't count, unless it fails: then the case is not repeated
			ObjectNode line = repeat > 1 ? execute(test) : null;
			for (int run = 1; run <= repeat; run++) {
				if (line == null || !line.hasNonNull("error")) line = execute(test);
				write(test, "run", run, line);
				if (line.hasNonNull("error")) break;
			}
			steps(test, "verify");
		}
		steps(test, "cleanup");
	}

	private boolean steps(JsonNode test, String name) {
		boolean ok = true;
		int run = 0;
		for (JsonNode step : test.path(name)) {
			ObjectNode line = execute(step);
			ok = ok && !line.hasNonNull("error");
			if (name.equals("setup")) line.putNull("result");
			write(test, name, ++run, line);
		}
		return ok;
	}

	private void write(JsonNode test, String step, int run, ObjectNode line) {
		line.set("id", test.get("id"));
		line.put("step", step).put("run", run);
		results.println(line);
		results.flush();
	}

	private ObjectNode execute(JsonNode step) {
		ObjectNode line = JSON.createObjectNode();
		long start = System.nanoTime();
		try {
			JsonNode result = call(step);
			line.put("ms", millis(start)).set("result", result);
			if (result != null && result.isArray()) line.put("rows", result.size());
		} catch (GatewayException e) {
			line.put("ms", millis(start)).putObject("error").put("code", e.code().text()).put("message", e.getMessage());
		} catch (RuntimeException e) {
			line.put("ms", millis(start)).putObject("error").put("code", "unknown").put("message", e.toString());
		}
		for (String key : List.of("rows", "result", "error")) if (!line.has(key)) line.putNull(key);
		return line;
	}

	private static double millis(long start) {
		return Math.round((System.nanoTime() - start) / 10_000.0) / 100.0;
	}

	private JsonNode call(JsonNode step) {
		String query = step.get("query").asText();
		JsonNode data = step.get("data");
		switch (step.get("operation").asText()) {
			case "executeScript":
				return client.executeScript(query, data, null);
			case "stream":
				QueryOptions options = new QueryOptions().batchSize(step.path("options").path("batchSize").asInt(1000));
				ArrayNode rows = JSON.createArrayNode();
				try (var stream = client.stream(query, data, options)) {
					for (ArrayNode batch = stream.nextBatch(); batch != null; batch = stream.nextBatch()) rows.addAll(batch);
				}
				return rows;
			default:
				return client.execute(query, data, null);
		}
	}
}
