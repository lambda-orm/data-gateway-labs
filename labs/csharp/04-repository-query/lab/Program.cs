using System.Text.Json;
using Countries.Domain;
using LambdaOrm.DataGateway;

// Connect to the schema lab of the gateway, with the API key of the .env
await using var client = await GatewayClient.ConnectAsync("http://localhost:9291/lab",
    new GatewayOptions { ApiKey = Environment.GetEnvironmentVariable("LAB_API_KEY") });
var json = new JsonSerializerOptions(GatewayClient.Json) { WriteIndented = true };

// The countries of data.json, with their states, read into the model that dgw build generated
var data = JsonSerializer.Deserialize<List<Country>>(File.ReadAllText("data.json"), GatewayClient.Json)!;
var countries = new CountryRepository(client);
// a query of the repository, built by its clauses: the countries with their states
await countries.Query().Include("p => p.states").BulkInsertAsync(data);

// the countries that start with A, as country and code, sorted: a map answers its own shape
var query = countries.Query()
    .Filter("p => p.name.startsWith('A')")
    .Map("p => { country: p.name, code: p.iso3 }")
    .Sort("p => p.country");
Console.WriteLine(query.Text);
foreach (var row in await query.ExecuteAsync<List<Row>>()) Console.WriteLine($"{row.Code} {row.Country}");

// the first country that starts with a letter, with its states that start with B
var first = await countries.Query()
    .Filter("p => p.name.startsWith(letter)")
    .Include("p => p.states.filter(s => s.name.startsWith('B'))")
    .Sort("p => p.name")
    .FirstAsync(new { letter = "B" }) ?? throw new Exception("no country that starts with B");
Console.WriteLine($"{first.Name}: {first.States?.Count ?? 0} states that start with B");

// delete everything
await new StateRepository(client).Query().DeleteAllAsync();
Console.WriteLine($"countries deleted: {await countries.Query().DeleteAllAsync()}");

record Row(string Country, string Code);
