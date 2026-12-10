package lab;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.lambdaorm.gateway.AdminClient;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

public class Main {
	private static final ObjectMapper JSON = new ObjectMapper();

	public static void main(String[] args) throws Exception {
		// the administration of the gateway (its management port): a session with the API key of the .env
		AdminClient admin = new AdminClient("http://localhost:9292");
		admin.login(AdminClient.apiKey(System.getenv("LAB_API_KEY")));
		try {
			// what λORM reads of the databases of the stage: by table, its columns (with their type), keys and relations
			JsonNode structure = admin.structure("lab", null, null);
			JSON.writerWithDefaultPrettyPrinter().writeValue(new File("mappings.json"), structure.path("mappings"));
			List<String> tables = new ArrayList<>();
			for (JsonNode entity : structure.path("mappings").path(0).path("entities")) tables.add(entity.path("name").asText());
			System.out.println("tables read: " + String.join(", ", tables));
			// the differences between the databases and the schema (fetch), as a job
			AdminClient.Job fetch = admin.command("lab", "fetch", null);
			for (JsonNode mapping : fetch.result()) {
				for (JsonNode entity : mapping.path("entities")) {
					List<String> differences = new ArrayList<>();
					for (JsonNode difference : entity.path("differences")) differences.add(difference.asText());
					System.out.println(entity.path("name").asText() + ": " + String.join(", ", differences));
				}
			}
		} finally {
			admin.logout();
		}
	}
}
