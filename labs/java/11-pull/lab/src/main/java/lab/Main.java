package lab;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.lambdaorm.gateway.AdminClient;
import java.nio.file.Files;
import java.nio.file.Path;

public class Main {
	private static final ObjectMapper JSON = new ObjectMapper();

	public static void main(String[] args) throws Exception {
		// the administration of the gateway (its management port): a session with the API key of the .env
		AdminClient admin = new AdminClient("http://localhost:9292");
		admin.login(AdminClient.apiKey(System.getenv("LAB_API_KEY")));
		try {
			// what pull would write in the lambdaORM.yaml: its diff
			JsonNode preview = admin.preview("lab", "pull", null);
			System.out.println("pull will change the lambdaORM.yaml: +" + preview.path("diff").path("added") + " -"
				+ preview.path("diff").path("removed") + " lines");
			// pull: the entities of the tables in the schema (the gateway writes the lambdaORM.yaml, a volume of this folder)
			AdminClient.Job pulled = admin.command("lab", "pull", null);
			System.out.println("pulled: " + pulled.result());
			Files.readAllLines(Path.of("lambdaORM.yaml")).stream().limit(12).forEach(System.out::println);
			// now the databases and the schema are the same
			AdminClient.Job fetch = admin.command("lab", "fetch", null);
			int differences = 0;
			for (JsonNode mapping : fetch.result()) differences += mapping.path("entities").size();
			System.out.println("differences after pull: " + differences);
		} finally {
			admin.logout();
		}
	}
}
