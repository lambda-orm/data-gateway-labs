using System.Text.Json;
using Countries.Domain;
using LambdaOrm.DataGateway;

// Connect to the schema lab of the gateway, with the API key of the .env
await using var client = await GatewayClient.ConnectAsync("http://localhost:9291/lab",
    new GatewayOptions { ApiKey = Environment.GetEnvironmentVariable("LAB_API_KEY") });
var json = new JsonSerializerOptions(GatewayClient.Json) { WriteIndented = true };

// the repositories that dgw build generated work on the connection to the gateway
var countries = new CountryRepository(client);
var states = new StateRepository(client);

// insert a country with its states
var country = new Country { Name = "Argentina", Iso3 = "ARG", States = [new State { Id = 1, Name = "Bs As" }, new State { Id = 2, Name = "Cordoba" }] };
await countries.InsertAsync(country, "p => p.states");
var inserted = await countries.Query().Filter("p => p.iso3 == iso3").Include("p => p.states").FirstAsync(new { iso3 = "ARG" });
Console.WriteLine(JsonSerializer.Serialize(inserted, GatewayClient.Json));

// get it, change its name and update it
var arg = await countries.Query().Filter("p => p.iso3 == 'ARG'").FirstAsync() ?? throw new Exception("ARG is not there");
Console.WriteLine($"name is {arg.Name}");
var original = arg.Name;
arg.Name += "1";
await countries.UpdateAsync(arg);

// get it modified, and set its name back
var modified = await countries.Query().Filter("p => p.iso3 == 'ARG'").FirstAsync() ?? throw new Exception("ARG is not there");
Console.WriteLine($"name is {modified.Name}");
modified.Name = original;
await countries.UpdateAsync(modified);

// delete its states and it
await states.Query().Filter("p => p.countryCode == 'ARG'").DeleteAllAsync();
await countries.DeleteAsync(modified);
Console.WriteLine($"countries left: {(await countries.ListAsync()).Count}");
