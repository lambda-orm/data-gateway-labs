// Runs the cases of raw/cases.json with the client of C#: one line of results.jsonl per execution. It does not decide
// whether a result is right: that is the step report
using System.Diagnostics;
using System.Text.Json.Nodes;
using LambdaOrm.DataGateway;

const string Raw = "/results/raw";
var cases = JsonNode.Parse(File.ReadAllText($"{Raw}/cases.json"))!.AsArray();
await using var client = await GatewayClient.ConnectAsync(Environment.GetEnvironmentVariable("DATA_GATEWAY_URL"),
    new GatewayOptions { ApiKey = Environment.GetEnvironmentVariable("DATA_GATEWAY_API_KEY"), Timeout = TimeSpan.FromMinutes(1) });
await using var file = new StreamWriter($"{Raw}/results.jsonl") { AutoFlush = true };

async Task<JsonNode?> Call(JsonNode step)
{
    var query = (string)step["query"]!;
    var data = step["data"];
    switch ((string)step["operation"]!)
    {
        case "executeScript":
            return await client.ExecuteScriptAsync(query, data);
        case "stream":
            var rows = new JsonArray();
            var options = new QueryOptions { BatchSize = (int?)step["options"]?["batchSize"] };
            await foreach (var batch in client.StreamBatchesAsync(query, data, options))
                foreach (var row in batch.ToList())
                {
                    batch.Remove(row);
                    rows.Add(row);
                }
            return rows;
        default:
            return await client.ExecuteAsync(query, data);
    }
}

async Task<JsonObject> Execute(JsonNode step)
{
    var watch = Stopwatch.StartNew();
    JsonNode? result = null;
    JsonObject? error = null;
    try
    {
        result = await Call(step);
    }
    catch (GatewayException e)
    {
        error = new JsonObject { ["code"] = e.Code.Text(), ["message"] = e.Message };
    }
    catch (Exception e)
    {
        error = new JsonObject { ["code"] = "unknown", ["message"] = $"{e.GetType().Name}: {e.Message}" };
    }
    return new JsonObject
    {
        ["ms"] = Math.Round(watch.Elapsed.TotalMilliseconds, 2), ["rows"] = (result as JsonArray)?.Count,
        ["result"] = result?.DeepClone(), ["error"] = error
    };
}

void Write(JsonNode test, string step, int run, JsonObject line)
{
    line["id"] = (string)test["id"]!;
    line["step"] = step;
    line["run"] = run;
    file.WriteLine(line.ToJsonString());
}

async Task<bool> Steps(JsonNode test, string name)
{
    var ok = true;
    var run = 0;
    foreach (var step in test[name]?.AsArray() ?? [])
    {
        var line = await Execute(step!);
        ok = ok && line["error"] == null;
        if (name == "setup") line["result"] = null;
        Write(test, name, ++run, line);
    }
    return ok;
}

var number = 0;
foreach (var test in cases)
{
    if (await Steps(test!, "setup"))
    {
        var repeat = (int?)test!["repeat"] ?? 1;
        // the warm-up doesn't count, unless it fails: then the case is not repeated
        var line = repeat > 1 ? await Execute(test) : null;
        for (var run = 1; run <= repeat; run++)
        {
            if (line?["error"] == null) line = await Execute(test);
            Write(test, "run", run, line);
            if (line["error"] != null) break;
        }
        await Steps(test, "verify");
    }
    await Steps(test!, "cleanup");
    Console.WriteLine($"[{++number}/{cases.Count}] {test!["id"]}");
}
