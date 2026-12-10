package lab

import com.fasterxml.jackson.databind.ObjectMapper
import io.github.lambdaorm.gateway.AdminClient
import io.github.lambdaorm.gateway.GatewayClient
import io.github.lambdaorm.gateway.GatewayOptions
import java.io.File

val json = ObjectMapper()

fun main() {
    // the administration of the gateway (its management port): a session with the API key of the .env
    val admin = AdminClient("http://localhost:9292")
    admin.login(AdminClient.apiKey(System.getenv("LAB_API_KEY")))
    try {
        val request = mapOf("data" to json.readTree(File("countries.json")), "name" to "Countries")
        // what incorporate would do: the diff of the lambdaORM.yaml, the rows of each entity and the sentences of its push
        val preview = admin.preview("lab", "incorporate", request)
        println("rows: ${preview.path("rows")}")
        // incorporate: the entities of the data in the schema, their tables and the data
        val job = admin.command("lab", "incorporate", request)
        println("incorporate: " + job.result().path("results").joinToString("; ") { it.path("description").asText() })
        File("lambdaORM.yaml").readLines().take(12).forEach(::println)
        // the data is there, with its relations
        val options = GatewayOptions.builder().apiKey(System.getenv("LAB_API_KEY")).build()
        GatewayClient.connect("http://localhost:9291/lab", options).use { client ->
            val argentina = client.execute("Countries.include(p => [p.region, p.timezones]).filter(p => p.name == name)", mapOf("name" to "Argentina"), null)
            println(argentina.toPrettyString())
        }
    } finally {
        admin.logout()
    }
}
