package lab

import com.fasterxml.jackson.databind.ObjectMapper
import countries.domain.Country
import io.github.lambdaorm.gateway.GatewayClient
import io.github.lambdaorm.gateway.GatewayOptions
import java.io.File

val json = ObjectMapper()

fun main() {
    // Connect to the schema lab of the gateway, with the API key of the .env
    val options = GatewayOptions.builder().apiKey(System.getenv("LAB_API_KEY")).build()
    GatewayClient.connect("http://localhost:9291/lab", options).use { client ->
        // The countries of data.json, with their states, read into the model that dgw build generated
        val data = json.readValue(File("data.json"), Array<Country>::class.java).toList()
        client.execute("Countries.bulkInsert().include(p => p.states)", data, null)

        // The states of Argentina whose name starts with C: the query is a text of λORM, its rows are read into the model
        val result = client.execute(
            "Countries.filter(p => p.iso3 == 'ARG').include(p => p.states.map(p => p.name).filter(p => p.name.startsWith('C')))",
            null, null, Array<Country>::class.java,
        )
        for (country in result) {
            println("${country.name} (${country.iso3})")
            country.states?.forEach { println("  ${it.name}") }
        }

        // Delete all the records
        client.execute("States.deleteAll()")
        client.execute("Countries.deleteAll()")
    }
}
