package lab

import com.fasterxml.jackson.databind.ObjectMapper
import io.github.lambdaorm.gateway.AdminClient
import java.io.File

val json = ObjectMapper()

fun main() {
    // the administration of the gateway (its management port): a session with the API key of the .env
    val admin = AdminClient("http://localhost:9292")
    admin.login(AdminClient.apiKey(System.getenv("LAB_API_KEY")))
    try {
        val request = mapOf("data" to json.readTree(File("countries.json")), "name" to "Countries")
        // what introspect would do: the diff of the lambdaORM.yaml, the rows of each entity and the sentences of its push
        val preview = admin.preview("lab", "introspect", request)
        println("rows: ${preview.path("rows")}")
        // introspect: the entities of the data in the schema, their tables
        val job = admin.command("lab", "introspect", request)
        println("introspect: " + job.result().path("results").joinToString("; ") { it.path("description").asText() })
        File("lambdaORM.yaml").readLines().take(12).forEach(::println)
    } finally {
        admin.logout()
    }
}
