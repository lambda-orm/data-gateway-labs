using System.Text.Json;
using Countries.Domain;
using LambdaOrm.DataGateway;

// Connect to the schema lab of the gateway, with the API key of the .env
await using var client = await GatewayClient.ConnectAsync("http://localhost:9291/lab",
    new GatewayOptions { ApiKey = Environment.GetEnvironmentVariable("LAB_API_KEY") });
var json = new JsonSerializerOptions(GatewayClient.Json) { WriteIndented = true };

// The countries of data.json, with their states, read into the model that dgw build generated
var data = JsonSerializer.Deserialize<List<Country>>(File.ReadAllText("data.json"), GatewayClient.Json)!;
await client.ExecuteAsync("Countries.bulkInsert().include(p => p.states)", data);

// The states of Argentina whose name starts with C: the query is a text of λORM, its rows are read into the model
var result = await client.ExecuteAsync<List<Country>>(
    "Countries.filter(p => p.iso3 == 'ARG').include(p => p.states.map(p => p.name).filter(p => p.name.startsWith('C')))");
foreach (var country in result)
{
    Console.WriteLine($"{country.Name} ({country.Iso3})");
    foreach (var state in country.States ?? []) Console.WriteLine($"  {state.Name}");
}

// Delete all the records
await client.ExecuteAsync("States.deleteAll()");
await client.ExecuteAsync("Countries.deleteAll()");
