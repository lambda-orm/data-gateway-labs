package app;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Runs one case of raw/cases.json (the variable CASE) with its variant: client, jpa or hibernate. */
public final class Main {
	private static final Path RAW = Path.of("/results/raw");
	private static final ObjectMapper JSON = new ObjectMapper();
	/** the JIT needs executions before the times are the ones of a program that is already running */
	private static final int WARM_RUNS = 5;
	private static final double WARM_MS = 5_000;
	/** only to check the results: almost without a warm-up, and one execution */
	private static final boolean QUICK = "1".equals(System.getenv("QUICK"));
	private static final double WARM_MOST_MS = 20_000;

	private Main() {
	}

	public static void main(String[] args) throws Exception {
		String id = System.getenv("CASE");
		JsonNode test = null;
		for (JsonNode c : JSON.readTree(new File(RAW + "/cases.json"))) if (c.get("id").asText().equals(id)) test = c;
		String variant = test.get("variant").asText();
		Integer batch = test.has("batch") ? test.get("batch").asInt() : null;
		try (Reader reader = variant.equals("client") ? new ClientReader() : new JpaReader(variant, batch)) {
			if (test.has("count")) writes(test, reader);
			else if (test.has("threads")) concurrent(test, reader);
			else timed(test, reader);
		} catch (Exception | OutOfMemoryError e) {
			write(JSON.createObjectNode().put("id", id).put("run", 1).put("ms", 0).set("error", error(e)));
		}
	}

	// ── one at a time ────────────────────────────────────────────────────────────────────────────────────────────────

	private static Reader.Result execute(JsonNode test, Reader reader) {
		Reader.Result result = new Reader.Result();
		if (test.has("keys")) {
			for (int i = 1; i <= test.get("keys").asInt(); i++) reader.read(test, orderKey(i), result);
		} else {
			reader.read(test, null, result);
		}
		return result;
	}

	private static void timed(JsonNode test, Reader reader) throws IOException {
		long start = System.nanoTime();
		int executions = 0;
		while (executions < 1 || !QUICK && millis(start) < WARM_MOST_MS && (executions < WARM_RUNS || millis(start) < WARM_MS)) {
			execute(test, reader);
			executions++;
		}
		double cpu = cpu();
		long trips = reader.trips();
		int repeat = QUICK ? 1 : test.get("repeat").asInt();
		for (int run = 1; run <= repeat; run++) {
			long begin = System.nanoTime();
			Reader.Result result = execute(test, reader);
			double ms = millis(begin);
			write(JSON.createObjectNode().put("id", test.get("id").asText()).put("run", run).putNull("error").put("ms", ms)
				.put("firstMs", ms).put("rows", result.rows).put("checksum", result.checksum));
		}
		end(test, start, executions + repeat, (cpu() - cpu) / repeat, (double) (reader.trips() - trips) / repeat);
	}

	/** As the reads, but each execution has its rows prepared before and checked after: neither its time nor its CPU count */
	private static void writes(JsonNode test, Reader reader) throws Exception {
		try (WriteTest write = new WriteTest(test, reader.writer())) {
			long start = System.nanoTime();
			int repeat = QUICK ? 1 : test.get("repeat").asInt();
			int executions = 0;
			int runs = 0;
			double worked = 0;
			double cpu = 0;
			long trips = 0;
			while (runs < repeat) {
				boolean warm = executions > 0 && (QUICK || executions >= WARM_RUNS && worked >= WARM_MS || worked >= WARM_MOST_MS);
				write.before();
				double cpuBefore = cpu();
				long tripsBefore = reader.trips();
				long begin = System.nanoTime();
				write.run();
				double ms = millis(begin);
				executions++;
				worked += ms;
				if (!warm) continue;
				cpu += cpu() - cpuBefore;
				trips += reader.trips() - tripsBefore;
				Reader.Result result = write.after();
				write(JSON.createObjectNode().put("id", test.get("id").asText()).put("run", ++runs).putNull("error").put("ms", ms)
					.put("firstMs", ms).put("rows", result.rows).put("checksum", result.checksum));
			}
			end(test, start, executions, cpu / repeat, (double) trips / repeat);
		}
	}

	private static void end(JsonNode test, long start, long executions, double cpuEach, double trips) throws IOException {
		write(JSON.createObjectNode().put("id", test.get("id").asText()).put("end", true).put("workMs", millis(start))
			.put("executions", executions).put("cpuEachMs", cpuEach).put("trips", trips)
			.put("peakKb", number("/proc/self/status", "VmHWM:\\s+(\\d+)")).put("cpuMs", cpu()));
	}

	// ── many at the same time ────────────────────────────────────────────────────────────────────────────────────────

	/** The calls of an operation: each one with its key, and the checksum that it gave the first time */
	private record Call(JsonNode query, int key) {
	}

	private static void concurrent(JsonNode test, Reader reader) throws Exception {
		long start = System.nanoTime();
		int threads = test.get("threads").asInt();
		int keys = test.get("keys").asInt();
		List<Call> calls = new ArrayList<>();
		for (int i = 1; i <= keys; i++) {
			for (JsonNode query : test.get("operations")) {
				calls.add(new Call(query, query.get("key").asText().equals("order") ? orderKey(i) : 3 * (i - 1) + 1));
			}
		}
		double[] expected = new double[calls.size()];
		int[] rows = new int[calls.size()];
		ExecutorService pool = Executors.newFixedThreadPool(threads);
		try {
			// each call once: their total is compared with the one of DuckDB, and each later call with its own
			List<Callable<Void>> first = new ArrayList<>();
			for (int i = 0; i < calls.size(); i++) {
				int n = i;
				first.add(() -> {
					Reader.Result result = new Reader.Result();
					reader.read(calls.get(n).query(), calls.get(n).key(), result);
					expected[n] = result.checksum;
					rows[n] = result.rows;
					return null;
				});
			}
			for (Future<Void> f : pool.invokeAll(first)) f.get();
			long warm = load(pool, threads, QUICK ? 1 : test.get("warmSeconds").asInt(), reader, calls, expected).calls;
			double cpu = cpu();
			long trips = reader.trips();
			Load load = load(pool, threads, QUICK ? 1 : test.get("seconds").asInt(), reader, calls, expected);
			double used = cpu() - cpu;
			Arrays.sort(load.times);
			ObjectNode line = JSON.createObjectNode().put("id", test.get("id").asText()).put("run", 1)
				.put("ms", at(load.times, 0.5)).put("firstMs", at(load.times, 0.5)).put("rows", Arrays.stream(rows).sum()).put("checksum", Arrays.stream(expected).sum())
				.put("calls", load.calls).put("callsPerSecond", load.calls / load.ms * 1000).put("wrong", load.wrong).put("failed", load.failed)
				.put("p50", at(load.times, 0.5)).put("p95", at(load.times, 0.95)).put("p99", at(load.times, 0.99))
				.put("programCores", used / load.ms);
			if (load.error == null) line.putNull("error");
			else line.set("error", error(load.error));
			write(line);
			end(test, start, calls.size() + warm + load.calls, used / load.calls, (double) (reader.trips() - trips) / load.calls);
		} finally {
			pool.shutdownNow();
		}
	}

	private static final class Load {
		private long calls;
		private long wrong;
		private long failed;
		private double ms;
		private double[] times = new double[0];
		private Throwable error;
	}

	private static Load load(ExecutorService pool, int threads, int seconds, Reader reader, List<Call> calls, double[] expected)
		throws Exception {
		long start = System.nanoTime();
		List<Callable<Load>> workers = new ArrayList<>();
		for (int t = 0; t < threads; t++) {
			// each thread begins at another call: they do not ask for the same at the same time. 7 and the calls have no common divisor
			int offset = (int) ((long) t * calls.size() / threads);
			workers.add(() -> {
				Load mine = new Load();
				double[] times = new double[1024];
				for (long i = offset; millis(start) < seconds * 1000.0; i++) {
					int n = (int) (i * 7 % calls.size());
					Reader.Result result = new Reader.Result();
					long begin = System.nanoTime();
					try {
						reader.read(calls.get(n).query(), calls.get(n).key(), result);
						if (Math.abs(result.checksum - expected[n]) > 1e-6 * Math.max(1, Math.abs(expected[n]))) mine.wrong++;
					} catch (RuntimeException e) {
						mine.failed++;
						mine.error = e;
					}
					if (mine.calls == times.length) times = Arrays.copyOf(times, times.length * 2);
					times[(int) mine.calls++] = millis(begin);
				}
				mine.times = Arrays.copyOf(times, (int) mine.calls);
				return mine;
			});
		}
		Load all = new Load();
		List<double[]> times = new ArrayList<>();
		for (Future<Load> f : pool.invokeAll(workers)) {
			Load one = f.get();
			all.calls += one.calls;
			all.wrong += one.wrong;
			all.failed += one.failed;
			if (one.error != null) all.error = one.error;
			times.add(one.times);
		}
		all.ms = millis(start);
		all.times = times.stream().flatMapToDouble(Arrays::stream).toArray();
		return all;
	}

	// ── what they share ──────────────────────────────────────────────────────────────────────────────────────────────

	/** The nth key of the orders of TPC-H, that uses 8 of each 32: 1 to 7, 32 to 39, 64 to 71… */
	private static int orderKey(int n) {
		return n / 8 * 32 + n % 8;
	}

	private static double at(double[] sorted, double p) {
		return sorted.length == 0 ? 0 : sorted[Math.max(0, (int) Math.ceil(sorted.length * p) - 1)];
	}

	private static double millis(long start) {
		return (System.nanoTime() - start) / 1e6;
	}

	/** The CPU that the container has used, in milliseconds */
	private static double cpu() throws IOException {
		return number("/sys/fs/cgroup/cpu.stat", "usage_usec (\\d+)") / 1000;
	}

	private static ObjectNode error(Throwable e) {
		Throwable cause = e;
		while (cause.getCause() != null) cause = cause.getCause();
		return JSON.createObjectNode().put("code", e.getClass().getSimpleName()).put("message", cause == e ? e.toString() : e + ": " + cause);
	}

	private static void write(JsonNode line) throws IOException {
		Files.writeString(RAW.resolve("results.jsonl"), line + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
	}

	private static double number(String path, String pattern) throws IOException {
		Matcher matcher = Pattern.compile(pattern).matcher(Files.readString(Path.of(path)));
		if (!matcher.find()) throw new IllegalStateException(path);
		return Double.parseDouble(matcher.group(1));
	}
}
