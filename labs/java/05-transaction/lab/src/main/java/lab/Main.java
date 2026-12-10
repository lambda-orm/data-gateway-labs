package lab;

import countries.domain.Country;
import countries.domain.State;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.lambdaorm.gateway.GatewayClient;
import io.github.lambdaorm.gateway.GatewayException;
import io.github.lambdaorm.gateway.GatewayOptions;
import java.util.List;
import java.util.Map;

public class Main {
	private static final ObjectMapper JSON = new ObjectMapper();

	public static void main(String[] args) throws Exception {
		// Connect to the schema lab of the gateway, with the API key of the .env
		GatewayOptions options = GatewayOptions.builder().apiKey(System.getenv("LAB_API_KEY")).build();
		try (GatewayClient client = GatewayClient.connect("http://localhost:9291/lab", options)) {
			Country country = new Country().setName("Argentina").setIso3("ARG")
				.setStates(List.of(new State().setId(1L).setName("Bs As"), new State().setId(2L).setName("Cordoba")));
			// the value of a script is the one of its last statement
			Country[] committed = client.executeScript(INSERT_AND_RENAME, Map.of("country", country), null, Country[].class);
			System.out.println("committed: " + JSON.writeValueAsString(committed));
			try {
				client.executeScript(INSERT_AND_FAIL, Map.of("country", new Country().setName("Brazil").setIso3("BRA")), null);
			} catch (GatewayException e) {
				System.out.println("rolled back: " + e.status() + " " + e.getMessage());
			}
			System.out.println("Brazil is there: " + (client.execute("Countries.filter(p => p.iso3 == 'BRA')").size() > 0));

			// delete everything, in one script too
			client.executeScript("orm.execute(\"States.deleteAll()\"); orm.execute(\"Countries.deleteAll()\")", null, null);
		}
	}

	// A script of λORM: its statements run in the gateway, in one transaction. All of them are written, or none.
	static final String INSERT_AND_RENAME = """
		orm.execute("Countries.insert().include(p => p.states)", country);
		orm.execute("Countries.updateAll(p => ({ name: name })).filter(p => p.iso3 == iso3)", { name: "Argentina!", iso3: country.iso3 });
		orm.execute("Countries.filter(p => p.iso3 == iso3).include(p => p.states)", { iso3: country.iso3 })
		""";

	// a script that fails after it wrote: nothing of it stays
	static final String INSERT_AND_FAIL = """
		orm.execute("Countries.insert()", country);
		throw { status: 422, message: "something went wrong after the insert" }
		""";

}
