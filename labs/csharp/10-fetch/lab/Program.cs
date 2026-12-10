using System.Text.Json;
using System.Text.Json.Nodes;
using LambdaOrm.DataGateway;

// the administration of the gateway (its management port): a session with the API key of the .env
using var admin = new AdminClient("http://localhost:9292");
await admin.LoginAsync(AdminClient.ApiKey(Environment.GetEnvironmentVariable("LAB_API_KEY")!));
try
{
    // what λORM reads of the databases of the stage: by table, its columns (with their type), keys and relations
    var structure = await admin.StructureAsync("lab");
    File.WriteAllText("mappings.json", structure?["mappings"]?.ToJsonString(new JsonSerializerOptions { WriteIndented = true }));
    var tables = structure!["mappings"]![0]!["entities"]!.AsArray().Select(e => e!["name"]!.GetValue<string>());
    Console.WriteLine($"tables read: {string.Join(", ", tables)}");
    // the differences between the databases and the schema (fetch), as a job
    var fetch = await admin.CommandAsync("lab", "fetch");
    foreach (var mapping in fetch.Result!.AsArray())
        foreach (var entity in mapping!["entities"]!.AsArray())
            Console.WriteLine($"{entity!["name"]}: {string.Join(", ", entity["differences"]!.AsArray().Select(d => d!.GetValue<string>()))}");
}
finally
{
    await admin.LogoutAsync();
}
