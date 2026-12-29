// Runs one case of raw/cases.json (the variable CASE) with its variant: client or efcore.
// The same steps as the programs of the other languages: a warm-up, the executions, and a line of JSON for each one
using System.Diagnostics;
using System.Globalization;
using System.Text.Json.Nodes;
using System.Text.RegularExpressions;

const string Raw = "/results/raw";
// the JIT needs executions before the times are the ones of a program that is already running
const int WarmRuns = 5, WarmMs = 5000, WarmMostMs = 20000;
var quick = Environment.GetEnvironmentVariable("QUICK") == "1";
var id = Environment.GetEnvironmentVariable("CASE")!;
var test = JsonNode.Parse(File.ReadAllText($"{Raw}/cases.json"))!.AsArray().First(c => (string)c!["id"]! == id)!;
var (keys, threads) = ((int?)test["keys"] ?? 0, (int?)test["threads"] ?? 0);

double Number(string path, string pattern) =>
    double.Parse(Regex.Match(File.ReadAllText(path), pattern).Groups[1].Value, CultureInfo.InvariantCulture);
// the CPU that the container has used, in milliseconds
double Cpu() => Number("/sys/fs/cgroup/cpu.stat", @"usage_usec (\d+)") / 1000;
// the nth key of the orders of TPC-H, that uses 8 of each 32: 1 to 7, 32 to 39, 64 to 71…
int OrderKey(int n) => n / 8 * 32 + n % 8;
double At(double[] sorted, double p) => sorted.Length == 0 ? 0 : sorted[Math.Max(0, (int)Math.Ceiling(sorted.Length * p) - 1)];
JsonObject Problem(Exception e) => new() { ["code"] = e.GetType().Name, ["message"] = (e.InnerException ?? e).Message };

void Write(JsonObject line)
{
    line["id"] = id;
    File.AppendAllText($"{Raw}/results.jsonl", line.ToJsonString() + "\n");
}

void End(Stopwatch work, long executions, double cpuEachMs, double trips) => Write(new JsonObject
{
    ["end"] = true, ["workMs"] = work.Elapsed.TotalMilliseconds, ["executions"] = executions, ["cpuEachMs"] = cpuEachMs, ["trips"] = trips,
    ["peakKb"] = Number("/proc/self/status", @"VmHWM:\s+(\d+)"), ["cpuMs"] = Cpu()
});

async Task<Result> Execute(IReader reader, Query query)
{
    if (keys == 0) return await reader.Read(query, null);
    var all = new Result(0, 0);
    for (var i = 1; i <= keys; i++) all += await reader.Read(query, OrderKey(i));
    return all;
}

async Task Timed(IReader reader)
{
    var (work, executions, repeat, query) = (Stopwatch.StartNew(), 0, quick ? 1 : (int)test["repeat"]!, new Query(test));
    while (executions < 1 || (!quick && work.ElapsedMilliseconds < WarmMostMs && (executions < WarmRuns || work.ElapsedMilliseconds < WarmMs)))
    {
        await Execute(reader, query);
        executions++;
    }
    var (used, trips) = (Cpu(), reader.Trips);
    for (var run = 1; run <= repeat; run++)
    {
        var watch = Stopwatch.StartNew();
        var found = await Execute(reader, query);
        var ms = watch.Elapsed.TotalMilliseconds;
        Write(new JsonObject { ["run"] = run, ["error"] = null, ["ms"] = ms, ["firstMs"] = ms, ["rows"] = found.Rows, ["checksum"] = found.Checksum });
    }
    End(work, executions + repeat, (Cpu() - used) / repeat, (double)(reader.Trips - trips) / repeat);
}

async Task<Loaded> Load(IReader reader, int seconds, (Query Query, int Key)[] calls, Result[] expected)
{
    var watch = Stopwatch.StartNew();
    var all = await Task.WhenAll(Enumerable.Range(0, threads).Select(t => Task.Run(async () =>
    {
        var own = new Loaded([], 0, 0, null, 0);
        // each caller begins at another call. 7 and the calls have no common divisor
        for (var i = t * calls.Length / threads; watch.Elapsed.TotalSeconds < seconds; i++)
        {
            var n = (int)((long)i * 7 % calls.Length);
            var begin = Stopwatch.GetTimestamp();
            try
            {
                var found = await reader.Read(calls[n].Query, calls[n].Key);
                var right = expected[n].Checksum;
                if (Math.Abs(found.Checksum - right) > 1e-6 * Math.Max(1, Math.Abs(right))) own.Wrong++;
            }
            catch (Exception e)
            {
                own.Failed++;
                own.Error = Problem(e);
            }
            own.Times.Add(Stopwatch.GetElapsedTime(begin).TotalMilliseconds);
        }
        return own;
    })));
    return new Loaded([.. all.SelectMany(a => a.Times)], all.Sum(a => a.Wrong), all.Sum(a => a.Failed), all.FirstOrDefault(a => a.Error != null)?.Error,
        watch.Elapsed.TotalMilliseconds);
}

async Task Concurrent(IReader reader)
{
    var work = Stopwatch.StartNew();
    var operations = test["operations"]!.AsArray().Select(o => new Query(o!)).ToArray();
    var calls = Enumerable.Range(1, keys).SelectMany(i => operations.Select(o => (o, o.Key == "order" ? OrderKey(i) : 3 * (i - 1) + 1))).ToArray();
    // each call once: their total is compared with the one of DuckDB, and each later call with its own
    var expected = new Result[calls.Length];
    var total = new Result(0, 0);
    for (var i = 0; i < calls.Length; i++) total += expected[i] = await reader.Read(calls[i].o, calls[i].Item2);
    var warm = (await Load(reader, quick ? 1 : (int)test["warmSeconds"]!, calls, expected)).Times.Count;
    var (used, trips) = (Cpu(), reader.Trips);
    var found = await Load(reader, quick ? 1 : (int)test["seconds"]!, calls, expected);
    var spent = Cpu() - used;
    var times = found.Times.Order().ToArray();
    Write(new JsonObject
    {
        ["run"] = 1, ["error"] = found.Error, ["ms"] = At(times, 0.5), ["firstMs"] = At(times, 0.5), ["rows"] = total.Rows, ["checksum"] = total.Checksum,
        ["calls"] = times.Length, ["callsPerSecond"] = times.Length / found.Ms * 1000, ["wrong"] = found.Wrong, ["failed"] = found.Failed,
        ["p50"] = At(times, 0.5), ["p95"] = At(times, 0.95), ["p99"] = At(times, 0.99), ["programCores"] = spent / found.Ms
    });
    End(work, calls.Length + warm + times.Length, spent / times.Length, (double)(reader.Trips - trips) / times.Length);
}

try
{
    await using var reader = await ((string)test["variant"]! == "client" ? ClientReader.Open() : EfCoreReader.Open());
    await (threads > 0 ? Concurrent(reader) : Timed(reader));
}
catch (Exception e)
{
    Write(new JsonObject { ["run"] = 1, ["ms"] = 0, ["error"] = Problem(e) });
}

record Loaded(List<double> Times, int Wrong, int Failed, JsonObject? Error, double Ms)
{
    public int Wrong { get; set; } = Wrong;
    public int Failed { get; set; } = Failed;
    public JsonObject? Error { get; set; } = Error;
}

/// <summary>What a query returned: its rows, and the total of their values</summary>
public readonly record struct Result(int Rows, double Checksum)
{
    public static Result operator +(Result a, Result b) => new(a.Rows + b.Rows, a.Checksum + b.Checksum);
    public static Result Of<T>(List<T> rows, Func<T, double> value) => new(rows.Count, rows.Sum(value));
}

/// <summary>A case, or an operation of the concurrent ones</summary>
sealed class Query(JsonNode node)
{
    public string Id { get; } = (string?)node["id"] ?? "";
    public string Shape { get; } = (string)node["shape"]!;
    public string Text { get; } = (string)node["query"]!;
    public string? Key { get; } = (string?)node["key"];
    public int Size { get; } = (int?)node["size"] ?? 0;
    public JsonNode? Data { get; } = node["data"];
}

/// <summary>A variant</summary>
interface IReader : IAsyncDisposable
{
    Task<Result> Read(Query query, int? key);
    long Trips { get; }
}
