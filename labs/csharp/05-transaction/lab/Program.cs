using System.Text.Json;
using Countries.Domain;
using LambdaOrm.DataGateway;

// A script of λORM: its statements run in the gateway, in one transaction. All of them are written, or none.
const string insertAndRename = """
    orm.execute("Countries.insert().include(p => p.states)", country);
    orm.execute("Countries.updateAll(p => ({ name: name })).filter(p => p.iso3 == iso3)", { name: "Argentina!", iso3: country.iso3 });
    orm.execute("Countries.filter(p => p.iso3 == iso3).include(p => p.states)", { iso3: country.iso3 })
    """;
// a script that fails after it wrote: nothing of it stays
const string insertAndFail = """
    orm.execute("Countries.insert()", country);
    throw { status: 422, message: "something went wrong after the insert" }
    """;

await using var client = await GatewayClient.ConnectAsync("http://localhost:9291/lab",
    new GatewayOptions { ApiKey = Environment.GetEnvironmentVariable("LAB_API_KEY") });

var country = new Country { Name = "Argentina", Iso3 = "ARG", States = [new State { Id = 1, Name = "Bs As" }, new State { Id = 2, Name = "Cordoba" }] };
// the value of a script is the one of its last statement
var committed = await client.ExecuteScriptAsync<List<Country>>(insertAndRename, new { country });
Console.WriteLine($"committed: {JsonSerializer.Serialize(committed, GatewayClient.Json)}");
try
{
    await client.ExecuteScriptAsync(insertAndFail, new { country = new Country { Name = "Brazil", Iso3 = "BRA" } });
}
catch (GatewayException e)
{
    Console.WriteLine($"rolled back: {e.Status} {e.Message}");
}
var bra = await client.ExecuteAsync<List<Country>>("Countries.filter(p => p.iso3 == 'BRA')");
Console.WriteLine($"Brazil is there: {bra.Count > 0}");

// delete everything, in one script too
await client.ExecuteScriptAsync("""orm.execute("States.deleteAll()"); orm.execute("Countries.deleteAll()")""");
