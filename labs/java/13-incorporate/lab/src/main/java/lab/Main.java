package lab;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.lambdaorm.gateway.AdminClient;
import io.github.lambdaorm.gateway.GatewayClient;
import io.github.lambdaorm.gateway.GatewayOptions;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class Main {
	private static final ObjectMapper JSON = new ObjectMapper();

	public static void main(String[] args) throws Exception {
		// the administration of the gateway (its management port): a session with the API key of the .env
		AdminClient admin = new AdminClient("http://localhost:9292");
		admin.login(AdminClient.apiKey(System.getenv("LAB_API_KEY")));
		try {
			Map<String, Object> request = Map.of("data", JSON.readTree(new File("countries.json")), "name", "Countries");
			// what incorporate would do: the diff of the lambdaORM.yaml, the rows of each entity and the sentences of its push
			JsonNode preview = admin.preview("lab", "incorporate", request);
			System.out.println("rows: " + preview.path("rows"));
			// incorporate: the entities of the data in the schema, their tables and the data
			AdminClient.Job job = admin.command("lab", "incorporate", request);
			List<String> done = new ArrayList<>();
			for (JsonNode result : job.result().path("results")) done.add(result.path("description").asText());
			System.out.println("incorporate: " + String.join("; ", done));
			Files.readAllLines(Path.of("lambdaORM.yaml")).stream().limit(12).forEach(System.out::println);
			// the data is there, with its relations
			GatewayOptions options = GatewayOptions.builder().apiKey(System.getenv("LAB_API_KEY")).build();
			try (GatewayClient client = GatewayClient.connect("http://localhost:9291/lab", options)) {
				JsonNode argentina = client.execute("Countries.include(p => [p.region, p.timezones]).filter(p => p.name == name)",
					Map.of("name", "Argentina"), null);
				System.out.println(argentina.toPrettyString());
			}
		} finally {
			admin.logout();
		}
	}
}
