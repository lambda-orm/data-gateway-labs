using System.Text.Json;
using System.Text.Json.Nodes;
using LambdaOrm.DataGateway;

// the administration of the gateway (its management port): a session with the API key of the .env
using var admin = new AdminClient("http://localhost:9292");
await admin.LoginAsync(AdminClient.ApiKey(Environment.GetEnvironmentVariable("LAB_API_KEY")!));
try
{
    var data = JsonNode.Parse(File.ReadAllText("countries.json"));
    var request = new CommandRequest { Data = data, Name = "Countries" };
    // what incorporate would do: the diff of the lambdaORM.yaml, the rows of each entity and the sentences of its push
    var preview = await admin.PreviewAsync("lab", "incorporate", request);
    Console.WriteLine($"rows: {preview["rows"]?.ToJsonString()}");
    // incorporate: the entities of the data in the schema, their tables and the data
    var job = await admin.CommandAsync("lab", "incorporate", request);
    var done = job.Result!["results"]!.AsArray().Select(r => r!["description"]!.GetValue<string>());
    Console.WriteLine($"incorporate: {string.Join("; ", done)}");
    Console.WriteLine(string.Join("\n", File.ReadAllLines("lambdaORM.yaml").Take(12)));
    // the data is there, with its relations
    await using var client = await GatewayClient.ConnectAsync("http://localhost:9291/lab",
        new GatewayOptions { ApiKey = Environment.GetEnvironmentVariable("LAB_API_KEY") });
    var argentina = await client.ExecuteAsync("Countries.include(p => [p.region, p.timezones]).filter(p => p.name == name)", new { name = "Argentina" });
    Console.WriteLine(argentina?.ToJsonString(new JsonSerializerOptions { WriteIndented = true }));
}
finally
{
    await admin.LogoutAsync();
}
