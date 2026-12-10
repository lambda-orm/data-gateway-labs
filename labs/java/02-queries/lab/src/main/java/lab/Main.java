package lab;

import countries.domain.Country;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.lambdaorm.gateway.GatewayClient;
import io.github.lambdaorm.gateway.GatewayOptions;
import java.io.File;
import java.util.List;
import java.util.Map;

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
			ObjectMapper pretty = JSON.copy().enable(com.fasterxml.jackson.databind.SerializationFeature.INDENT_OUTPUT)
				.setSerializationInclusion(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL);

			System.out.println("3 countries with their states");
			List<Country> countries = client.execute("Countries.include(p => p.states.map(p => p.name)).sort(p => p.name).page(1, 3)", null,
				null, new TypeReference<List<Country>>() {
				});
			System.out.println(pretty.writeValueAsString(countries));

			System.out.println("2 countries with some fields of their states");
			countries = client.execute("Countries.include(p => p.states.map(p => [p.name, p.latitude, p.longitude])).sort(p => p.name).page(1, 2)",
				null, null, new TypeReference<List<Country>>() {
				});
			System.out.println(pretty.writeValueAsString(countries));

			// a map answers its own shape: a record of the program
			System.out.println("The number of countries by region");
			List<ByRegion> regions = client.execute("Countries.map(p => { region: p.region, count: count(p.iso3) }).sort(p => desc(p.count))",
				null, null, new TypeReference<List<ByRegion>>() {
				});
			for (ByRegion region : regions) System.out.println(region.region() + ": " + region.count());

			// a query with variables: the countries of a region
			System.out.println("5 countries of Oceania");
			System.out.println(client.execute("Countries.filter(p => p.region == region).map(p => p.name).sort(p => p.name).page(1, 5)",
				Map.of("region", "Oceania"), null).toPrettyString());

			client.execute("States.deleteAll()");
			client.execute("Countries.deleteAll()");
		}
	}

	record ByRegion(String region, int count) {
	}
}
