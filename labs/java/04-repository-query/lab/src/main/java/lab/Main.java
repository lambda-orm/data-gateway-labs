package lab;

import countries.domain.Country;
import countries.domain.CountryRepository;
import countries.domain.StateRepository;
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
			CountryRepository countries = new CountryRepository(client);
			// a query of the repository, built by its clauses: the countries with their states
			countries.query().include("p => p.states").bulkInsert(data);

			// the countries that start with A, as country and code, sorted: a map answers its own shape
			var query = countries.query()
				.filter("p => p.name.startsWith('A')")
				.map("p => { country: p.name, code: p.iso3 }")
				.sort("p => p.country");
			System.out.println(query.text());
			for (Row row : query.execute(null, Row[].class)) System.out.println(row.code() + " " + row.country());

			// the first country that starts with a letter, with its states that start with B
			Country first = countries.query()
				.filter("p => p.name.startsWith(letter)")
				.include("p => p.states.filter(s => s.name.startsWith('B'))")
				.sort("p => p.name")
				.first(Map.of("letter", "B"));
			System.out.println(first.getName() + ": " + first.getStates().size() + " states that start with B");

			// delete everything
			new StateRepository(client).query().deleteAll(null);
			System.out.println("countries deleted: " + countries.query().deleteAll(null));
		}
	}

	record Row(String country, String code) {
	}
}
