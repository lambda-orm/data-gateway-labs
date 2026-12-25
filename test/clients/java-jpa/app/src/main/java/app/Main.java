package app;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.github.lambdaorm.gateway.GatewayException;
import io.github.lambdaorm.gateway.jpa.core.domain.PersistenceError;
import jakarta.persistence.EntityExistsException;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.Persistence;
import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/**
 * Runs the cases of raw/cases.json with JPA: one line of results.jsonl per execution. It does not decide
 * whether a result is right: that is the step report.
 */
public final class Main {
	private static final String RAW = "/results/raw";

	private final Operations operations;
	private final PrintWriter results;

	private Main(Operations operations, PrintWriter results) {
		this.operations = operations;
		this.results = results;
	}

	public static void main(String[] args) throws IOException {
		JsonNode cases = Json.MAPPER.readTree(new File(RAW + "/cases.json"));
		Map<String, String> properties = Map.of("lambdaorm.gateway.url", System.getenv("DATA_GATEWAY_URL") + "?timeout=60000",
			"lambdaorm.gateway.apiKey", System.getenv("DATA_GATEWAY_API_KEY"));
		try (EntityManagerFactory factory = Persistence.createEntityManagerFactory("tpch", properties);
			PrintWriter results = new PrintWriter(RAW + "/results.jsonl", StandardCharsets.UTF_8)) {
			Main main = new Main(new Operations(factory), results);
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
		ObjectNode line = Json.MAPPER.createObjectNode();
		long start = System.nanoTime();
		try {
			Operations.Result result = operations.run(step);
			line.put("ms", millis(start)).set("result", result.value());
			line.put("rows", result.rows());
		} catch (RuntimeException e) {
			line.put("ms", millis(start)).putObject("error").put("code", code(e)).put("message", message(e));
		}
		line.put("sent", operations.sent(step.get("query").asText()));
		for (String key : List.of("rows", "result", "error")) if (!line.has(key)) line.putNull(key);
		return line;
	}

	private static double millis(long start) {
		return Math.round((System.nanoTime() - start) / 10_000.0) / 100.0;
	}

	/** The error as an application of JPA knows it, with the codes of the clients: by its exception, or by the code of the gateway */
	private static String code(Throwable error) {
		for (Throwable e = error; e != null; e = e.getCause()) {
			if (e instanceof EntityExistsException) return "unique";
			if (e instanceof PersistenceError gateway && gateway.code() != null) return gateway.code();
			if (e instanceof GatewayException gateway) return gateway.code().text();
		}
		// a JPQL that is not valid, or an error of the application itself
		return error instanceof IllegalArgumentException || error instanceof Operations.ApplicationException ? "invalid" : "unknown";
	}

	private static String message(Throwable error) {
		StringBuilder text = new StringBuilder(error.toString());
		for (Throwable e = error.getCause(); e != null; e = e.getCause())
			if (e.getMessage() != null && text.indexOf(e.getMessage()) < 0) text.append(" <- ").append(e);
		return text.toString();
	}
}
