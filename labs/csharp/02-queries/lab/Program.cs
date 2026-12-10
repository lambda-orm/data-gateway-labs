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

Console.WriteLine("3 countries with their states");
var countries = await client.ExecuteAsync<List<Country>>("Countries.include(p => p.states.map(p => p.name)).sort(p => p.name).page(1, 3)");
Console.WriteLine(JsonSerializer.Serialize(countries, json));

Console.WriteLine("2 countries with some fields of their states");
countries = await client.ExecuteAsync<List<Country>>(
    "Countries.include(p => p.states.map(p => [p.name, p.latitude, p.longitude])).sort(p => p.name).page(1, 2)");
Console.WriteLine(JsonSerializer.Serialize(countries, json));

// a map answers its own shape: a record of the program
Console.WriteLine("The number of countries by region");
var regions = await client.ExecuteAsync<List<ByRegion>>("Countries.map(p => { region: p.region, count: count(p.iso3) }).sort(p => desc(p.count))");
Console.WriteLine(JsonSerializer.Serialize(regions, json));

// a query with variables: the countries of a region
Console.WriteLine("5 countries of Oceania");
var inRegion = await client.ExecuteAsync("Countries.filter(p => p.region == region).map(p => p.name).sort(p => p.name).page(1, 5)", new { region = "Oceania" });
Console.WriteLine(inRegion?.ToJsonString(json));

await client.ExecuteAsync("States.deleteAll()");
await client.ExecuteAsync("Countries.deleteAll()");

record ByRegion(string Region, int Count);
