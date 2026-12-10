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
        // what pull would write in the lambdaORM.yaml: its diff
        val preview = admin.preview("lab", "pull", null)
        println("pull will change the lambdaORM.yaml: +${preview.path("diff").path("added")} -${preview.path("diff").path("removed")} lines")
        // pull: the entities of the tables in the schema (the gateway writes the lambdaORM.yaml, a volume of this folder)
        val pulled = admin.command("lab", "pull", null)
        println("pulled: ${pulled.result()}")
        File("lambdaORM.yaml").readLines().take(12).forEach(::println)
        // now the databases and the schema are the same
        val fetch = admin.command("lab", "fetch", null)
        println("differences after pull: ${fetch.result().sumOf { it.path("entities").size() }}")
    } finally {
        admin.logout()
    }
}
