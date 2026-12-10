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
    // what introspect would do: the diff of the lambdaORM.yaml, the rows of each entity and the sentences of its push
    var preview = await admin.PreviewAsync("lab", "introspect", request);
    Console.WriteLine($"rows: {preview["rows"]?.ToJsonString()}");
    // introspect: the entities of the data in the schema, their tables
    var job = await admin.CommandAsync("lab", "introspect", request);
    var done = job.Result!["results"]!.AsArray().Select(r => r!["description"]!.GetValue<string>());
    Console.WriteLine($"introspect: {string.Join("; ", done)}");
    Console.WriteLine(string.Join("\n", File.ReadAllLines("lambdaORM.yaml").Take(12)));
}
finally
{
    await admin.LogoutAsync();
}
