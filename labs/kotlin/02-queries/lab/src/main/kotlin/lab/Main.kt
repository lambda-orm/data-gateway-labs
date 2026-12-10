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
        val pretty = json.writerWithDefaultPrettyPrinter()

        println("3 countries with their states")
        var countries = client.execute("Countries.include(p => p.states.map(p => p.name)).sort(p => p.name).page(1, 3)", null, null, Array<Country>::class.java)
        println(pretty.writeValueAsString(countries))

        println("2 countries with some fields of their states")
        countries = client.execute(
            "Countries.include(p => p.states.map(p => [p.name, p.latitude, p.longitude])).sort(p => p.name).page(1, 2)",
            null, null, Array<Country>::class.java,
        )
        println(pretty.writeValueAsString(countries))

        // a map answers its own shape: a class of the program
        println("The number of countries by region")
        val regions = client.execute("Countries.map(p => { region: p.region, count: count(p.iso3) }).sort(p => desc(p.count))", null, null, Array<ByRegion>::class.java)
        regions.forEach { println("${it.region}: ${it.count}") }

        // a query with variables: the countries of a region
        println("5 countries of Oceania")
        println(client.execute("Countries.filter(p => p.region == region).map(p => p.name).sort(p => p.name).page(1, 5)", mapOf("region" to "Oceania"), null).toPrettyString())

        client.execute("States.deleteAll()")
        client.execute("Countries.deleteAll()")
    }
}

class ByRegion(var region: String? = null, var count: Int? = null)
