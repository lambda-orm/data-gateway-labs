package lab;

import countries.domain.Country;
import countries.domain.State;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.lambdaorm.gateway.GatewayClient;
import io.github.lambdaorm.gateway.GatewayOptions;
import java.io.File;
import java.util.List;

public class Main {
	private static final ObjectMapper JSON = new ObjectMapper();

	public static void main(String[] args) throws Exception {
		// Connect to the schema lab of the gateway, with the API key of the .env
		GatewayOptions options = GatewayOptions.builder().apiKey(System.getenv("LAB_API_KEY")).build();
		try (GatewayClient client = GatewayClient.connect("http://localhost:9291/lab", options)) {
			// The countries of data.json, with their states, read into the model that dgw build generated
			List<Country> data = JSON.readValue(new File("data.json"), new TypeReference<List<Country>>() {
			});
			client.execute("Countries.bulkInsert().include(p => p.states)", data, null);

			// The states of Argentina whose name starts with C: the query is a text of λORM, its rows are read into the model
			List<Country> result = client.execute(
				"Countries.filter(p => p.iso3 == 'ARG').include(p => p.states.map(p => p.name).filter(p => p.name.startsWith('C')))", null,
				null, new TypeReference<List<Country>>() {
				});
			for (Country country : result) {
				System.out.println(country.getName() + " (" + country.getIso3() + ")");
				for (State state : country.getStates()) System.out.println("  " + state.getName());
			}

			// Delete all the records
			client.execute("States.deleteAll()");
			client.execute("Countries.deleteAll()");
		}
	}
}
