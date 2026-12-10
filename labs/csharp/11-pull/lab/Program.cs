using System.Text.Json;
using System.Text.Json.Nodes;
using LambdaOrm.DataGateway;

// the administration of the gateway (its management port): a session with the API key of the .env
using var admin = new AdminClient("http://localhost:9292");
await admin.LoginAsync(AdminClient.ApiKey(Environment.GetEnvironmentVariable("LAB_API_KEY")!));
try
{
    // what pull would write in the lambdaORM.yaml: its diff
    var preview = await admin.PreviewAsync("lab", "pull");
    Console.WriteLine($"pull will change the lambdaORM.yaml: +{preview["diff"]?["added"]} -{preview["diff"]?["removed"]} lines");
    // pull: the entities of the tables in the schema (the gateway writes the lambdaORM.yaml, a volume of this folder)
    var pulled = await admin.CommandAsync("lab", "pull");
    Console.WriteLine($"pulled: {pulled.Result?.ToJsonString()}");
    Console.WriteLine(string.Join("\n", File.ReadAllLines("lambdaORM.yaml").Take(12)));
    // now the databases and the schema are the same
    var fetch = await admin.CommandAsync("lab", "fetch");
    var differences = fetch.Result!.AsArray().Sum(m => m!["entities"]!.AsArray().Count);
    Console.WriteLine($"differences after pull: {differences}");
}
finally
{
    await admin.LogoutAsync();
}
