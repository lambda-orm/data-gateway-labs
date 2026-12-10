package lab;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.lambdaorm.gateway.AdminClient;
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
			// what introspect would do: the diff of the lambdaORM.yaml, the rows of each entity and the sentences of its push
			JsonNode preview = admin.preview("lab", "introspect", request);
			System.out.println("rows: " + preview.path("rows"));
			// introspect: the entities of the data in the schema, their tables
			AdminClient.Job job = admin.command("lab", "introspect", request);
			List<String> done = new ArrayList<>();
			for (JsonNode result : job.result().path("results")) done.add(result.path("description").asText());
			System.out.println("introspect: " + String.join("; ", done));
			Files.readAllLines(Path.of("lambdaORM.yaml")).stream().limit(12).forEach(System.out::println);
		} finally {
			admin.logout();
		}
	}
}
