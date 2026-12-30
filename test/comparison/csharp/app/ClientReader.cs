using System.Text.Json.Nodes;
using LambdaOrm.DataGateway;

/// <summary>λORM with its client: the query of λORM, as it is in the case, read into objects</summary>
sealed class ClientReader : IReader
{
    readonly GatewayClient client;
    long requests;

    ClientReader(GatewayClient client) => this.client = client;

    public static async Task<IReader> Open() => new ClientReader(await GatewayClient.ConnectAsync(
        Environment.GetEnvironmentVariable("DATA_GATEWAY_URL"),
        new GatewayOptions { ApiKey = Environment.GetEnvironmentVariable("DATA_GATEWAY_API_KEY"), Timeout = TimeSpan.FromMinutes(10) }));

    public Task<Result> Read(Query q, int? key) => q.Shape switch
    {
        "line" => Rows<LineItem>(q, key, Value.Of),
        "stream" => Stream(q),
        "price" => Rows<LinePrice>(q, key, l => l.ExtendedPrice),
        "find" or "order" => Rows<Order>(q, key, Value.Of),
        "orderCustomer" => Rows<Order>(q, key, Value.WithCustomer),
        "orderLines" => Rows<Order>(q, key, Value.WithLines),
        "orderFull" => Rows<Order>(q, key, Value.Full),
        "chain" => Rows<LineItem>(q, key, Value.Chain),
        "tree" => Rows<Customer>(q, key, Value.Tree),
        "deep" => Rows<Supplier>(q, key, Value.Deep),
        "detail" => Rows<LineDetail>(q, key, l => l.ExtendedPrice),
        "top" => Rows<TopOrder>(q, key, t => t.Revenue),
        "pricing" => Rows<Pricing>(q, key, p => p.SumCharge),
        "nation" => Rows<NationTotal>(q, key, n => n.Total + n.Lines),
        "customerTotal" => Rows<CustomerTotal>(q, key, c => c.Total + c.Orders),
        "status" => Rows<StatusTotal>(q, key, s => s.Total + s.Orders),
        "partLine" => Rows<PartLine>(q, key, l => l.ExtendedPrice),
        _ => throw new ArgumentException(q.Shape)
    };

    async Task<Result> Rows<T>(Query q, int? key, Func<T, double> value)
    {
        Interlocked.Increment(ref requests);
        var data = q.Data?.DeepClone().AsObject() ?? new JsonObject();
        if (key != null) data["key"] = key;
        return Result.Of(await client.ExecuteAsync<List<T>>(q.Text, data), value);
    }

    async Task<Result> Stream(Query q)
    {
        Interlocked.Increment(ref requests);
        var all = new Result(0, 0);
        await foreach (var line in client.StreamAsync<LineItem>(q.Text, q.Data)) all += new Result(1, line.ExtendedPrice);
        return all;
    }

    public long Trips => Interlocked.Read(ref requests);

    public ValueTask DisposeAsync() => client.DisposeAsync();
}
