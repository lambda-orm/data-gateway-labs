package lab;

import countries.domain.Country;
import countries.domain.CountryRepository;
import countries.domain.State;
import countries.domain.StateRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.lambdaorm.gateway.GatewayClient;
import io.github.lambdaorm.gateway.GatewayOptions;
import java.util.List;
import java.util.Map;

public class Main {
	private static final ObjectMapper JSON = new ObjectMapper();

	public static void main(String[] args) throws Exception {
		// Connect to the schema lab of the gateway, with the API key of the .env
		GatewayOptions options = GatewayOptions.builder().apiKey(System.getenv("LAB_API_KEY")).build();
		try (GatewayClient client = GatewayClient.connect("http://localhost:9291/lab", options)) {
			// the repositories that dgw build generated work on the connection to the gateway
			CountryRepository countries = new CountryRepository(client);
			StateRepository states = new StateRepository(client);

			// insert a country with its states
			Country country = new Country().setName("Argentina").setIso3("ARG")
				.setStates(List.of(new State().setId(1L).setName("Bs As"), new State().setId(2L).setName("Cordoba")));
			countries.insert(country, "p => p.states");
			Country inserted = countries.query().filter("p => p.iso3 == iso3").include("p => p.states").first(Map.of("iso3", "ARG"));
			System.out.println(JSON.writeValueAsString(inserted));

			// get it, change its name and update it
			Country arg = countries.query().filter("p => p.iso3 == 'ARG'").first(null);
			System.out.println("name is " + arg.getName());
			String original = arg.getName();
			arg.setName(arg.getName() + "1");
			countries.update(arg);

			// get it modified, and set its name back
			Country modified = countries.query().filter("p => p.iso3 == 'ARG'").first(null);
			System.out.println("name is " + modified.getName());
			modified.setName(original);
			countries.update(modified);

			// delete its states and it
			states.query().filter("p => p.countryCode == 'ARG'").deleteAll(null);
			countries.delete(modified);
			System.out.println("countries left: " + countries.list().size());
		}
	}
}
