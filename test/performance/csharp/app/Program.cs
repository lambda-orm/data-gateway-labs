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

// a relation without rows does not come
double Total<T>(List<T>? rows, Func<T, double> value) => rows?.Sum(value) ?? 0;
double Groups(List<Group>? rows) => Total(rows, g => g.Lines + g.Total);

Task<JsonObject> Execute() => (string)test["shape"]! switch
{
    "flat" => Read<LineItem>(l => l.ExtendedPrice),
    "narrow" => Read<LinePrice>(l => l.ExtendedPrice),
    "nested" => Read<Order>(o => o.Customer!.AcctBal + o.LineItems!.Sum(l => l.ExtendedPrice)),
    "chain" => Read<LineItem>(l => l.ExtendedPrice + l.Order!.TotalPrice + l.Order.Customer!.AcctBal + l.Order.Customer.Nation!.Region!.RegionKey
        + l.Part!.RetailPrice + l.Supplier!.AcctBal + l.Supplier.Nation!.Region!.RegionKey),
    "tree" => Read<Customer>(c => c.AcctBal + (c.Nation?.Region!.RegionKey ?? 0) + Total(c.Orders, o => o.TotalPrice
        + Total(o.LineItems, l => l.ExtendedPrice + (l.Part?.RetailPrice ?? 0) + (l.Supplier?.AcctBal ?? 0)))),
    "brief" => Read<BriefCustomer>(c => c.AcctBal + Total(c.Orders, o => o.TotalPrice + Total(o.LineItems, l => l.ExtendedPrice))),
    "years" => Read<CustomerYears>(c => Total(c.Orders, y => y.Orders + y.Total)),
    "modes" => Read<CustomerModes>(c => Total(c.Orders, o => o.TotalPrice + Groups(o.LineItems))),
    "brands" => Read<SupplierBrands>(s => Groups(s.LineItems)),
    "regions" => Read<RegionTotals>(r => Total(r.Nations, n => Groups(n.Customers) + Groups(n.Suppliers))),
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
    string ShipInstruct, string ShipMode, string Remark, Order? Order = null, Part? Part = null, Supplier? Supplier = null);
record LinePrice(int OrderKey, int LineNumber, double ExtendedPrice);
record Customer(int CustKey, string Name, string Address, int NationKey, string Phone, double AcctBal, string MktSegment, string Remark,
    Nation? Nation = null, List<Order>? Orders = null);
record Order(int OrderKey, int CustKey, string OrderStatus, double TotalPrice, DateTime OrderDate, string OrderPriority,
    string Clerk, int ShipPriority, string Remark, Customer? Customer = null, List<LineItem>? LineItems = null);
record Region(int RegionKey, string Name, string Remark);
record Nation(int NationKey, string Name, int RegionKey, string Remark, Region? Region = null);
record Part(int PartKey, string Name, string Mfgr, string Brand, string Type, int PartSize, string Container, double RetailPrice, string Remark);
record Supplier(int SuppKey, string Name, string Address, int NationKey, string Phone, double AcctBal, string Remark, Nation? Nation = null);
// the rows with only some columns, or with the totals of a relation
record Named(string Name, Named? Region = null);
record Group(int Lines, double Total, string? Name = null);
record BriefLine(double Quantity, double ExtendedPrice, Named Part, Named Supplier);
record BriefOrder(DateTime OrderDate, double TotalPrice, List<BriefLine>? LineItems = null);
record BriefCustomer(string Name, double AcctBal, Named Nation, List<BriefOrder>? Orders = null);
record YearTotal(int Year, int Orders, double Total);
record CustomerYears(int CustKey, string Name, List<YearTotal>? Orders = null);
record OrderModes(int OrderKey, double TotalPrice, List<Group>? LineItems = null);
record CustomerModes(int CustKey, string Name, List<OrderModes>? Orders = null);
record SupplierBrands(int SuppKey, string Name, Named Nation, List<Group>? LineItems = null);
record NationTotals(string Name, List<Group>? Customers = null, List<Group>? Suppliers = null);
record RegionTotals(string Name, List<NationTotals>? Nations = null);
record Pricing(string ReturnFlag, string LineStatus, double SumQty, double SumBase, double SumDisc, double SumCharge,
    double AvgQty, double AvgPrice, double AvgDisc, int Orders);
