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
        // what λORM reads of the databases of the stage: by table, its columns (with their type), keys and relations
        val structure = admin.structure("lab", null, null)
        json.writerWithDefaultPrettyPrinter().writeValue(File("mappings.json"), structure.path("mappings"))
        println("tables read: " + structure.path("mappings").path(0).path("entities").joinToString(", ") { it.path("name").asText() })
        // the differences between the databases and the schema (fetch), as a job
        val fetch = admin.command("lab", "fetch", null)
        for (mapping in fetch.result()) {
            for (entity in mapping.path("entities")) {
                println(entity.path("name").asText() + ": " + entity.path("differences").joinToString(", ") { it.asText() })
            }
        }
    } finally {
        admin.logout()
    }
}
