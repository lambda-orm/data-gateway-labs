// Runs one query of raw/cases.json (the variable CASE): each execution reads its rows into records, and writes its time,
// its rows and a checksum. The last line has the memory and the CPU of the whole process
using System.Diagnostics;
using System.Globalization;
using System.Text.Json.Nodes;
using System.Text.RegularExpressions;
using LambdaOrm.DataGateway;

const string Raw = "/results/raw";
var id = Environment.GetEnvironmentVariable("CASE")!;
var test = JsonNode.Parse(File.ReadAllText($"{Raw}/cases.json"))!.AsArray().First(c => (string)c!["id"]! == id)!;
await using var client = await GatewayClient.ConnectAsync(Environment.GetEnvironmentVariable("DATA_GATEWAY_URL"),
    new GatewayOptions { ApiKey = Environment.GetEnvironmentVariable("DATA_GATEWAY_API_KEY"), Timeout = TimeSpan.FromMinutes(10) });

async Task<JsonObject> Read<T>(Func<T, double> value)
{
    var (query, data) = ((string)test["query"]!, test["data"]);
    var watch = Stopwatch.StartNew();
    double? first = null;
    var (rows, checksum) = (0, 0.0);
    JsonObject? error = null;
    try
    {
        if ((string)test["operation"]! == "stream")
        {
            await foreach (var row in client.StreamAsync<T>(query, data))
            {
                first ??= watch.Elapsed.TotalMilliseconds;
                rows++;
                checksum += value(row);
            }
        }
        else
        {
            var list = await client.ExecuteAsync<List<T>>(query, data);
            first = watch.Elapsed.TotalMilliseconds;
            rows = list.Count;
            foreach (var row in list) checksum += value(row);
        }
    }
    catch (GatewayException e)
    {
        error = new JsonObject { ["code"] = e.Code.Text(), ["message"] = e.Message };
    }
    return new JsonObject
    {
        ["id"] = id, ["ms"] = watch.Elapsed.TotalMilliseconds, ["firstMs"] = first, ["rows"] = rows, ["checksum"] = checksum, ["error"] = error
    };
}

Task<JsonObject> Execute() => (string)test["shape"]! switch
{
    "flat" => Read<LineItem>(l => l.ExtendedPrice),
    "narrow" => Read<LinePrice>(l => l.ExtendedPrice),
    "nested" => Read<Order>(o => o.Customer.AcctBal + o.LineItems.Sum(l => l.ExtendedPrice)),
    _ => Read<Pricing>(p => p.SumCharge)
};

double Number(string path, string pattern) =>
    double.Parse(Regex.Match(File.ReadAllText(path), pattern).Groups[1].Value, CultureInfo.InvariantCulture);

void Write(JsonObject line) => File.AppendAllText($"{Raw}/results.jsonl", line.ToJsonString() + "\n");

var work = Stopwatch.StartNew();
var line = await Execute(); // the warm-up
for (var run = 1; run <= (int)test["repeat"]!; run++)
{
    if (line["error"] == null) line = await Execute();
    line["run"] = run;
    Write(line);
    if (line["error"] != null) break;
}
Write(new JsonObject
{
    ["id"] = id, ["end"] = true, ["workMs"] = work.Elapsed.TotalMilliseconds,
    ["peakKb"] = Number("/proc/self/status", @"VmHWM:\s+(\d+)"),
    ["cpuMs"] = Number("/sys/fs/cgroup/cpu.stat", @"usage_usec (\d+)") / 1000
});

record LineItem(int OrderKey, int PartKey, int SuppKey, int LineNumber, double Quantity, double ExtendedPrice, double Discount,
    double Tax, string ReturnFlag, string LineStatus, DateTime ShipDate, DateTime CommitDate, DateTime ReceiptDate,
    string ShipInstruct, string ShipMode, string Remark);
record LinePrice(int OrderKey, int LineNumber, double ExtendedPrice);
record Customer(int CustKey, string Name, string Address, int NationKey, string Phone, double AcctBal, string MktSegment, string Remark);
record Order(int OrderKey, int CustKey, string OrderStatus, double TotalPrice, DateTime OrderDate, string OrderPriority,
    string Clerk, int ShipPriority, string Remark, Customer Customer, List<LineItem> LineItems);
record Pricing(string ReturnFlag, string LineStatus, double SumQty, double SumBase, double SumDisc, double SumCharge,
    double AvgQty, double AvgPrice, double AvgDisc, int Orders);
