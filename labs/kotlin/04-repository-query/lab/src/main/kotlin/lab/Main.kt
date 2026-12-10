package lab

import com.fasterxml.jackson.databind.ObjectMapper
import countries.domain.Country
import countries.domain.CountryRepository
import countries.domain.StateRepository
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
        val countries = CountryRepository(client)
        // a query of the repository, built by its clauses: the countries with their states
        countries.query().include("p => p.states").bulkInsert(data)

        // the countries that start with A, as country and code, sorted: a map answers its own shape
        val query = countries.query()
            .filter("p => p.name.startsWith('A')")
            .map("p => { country: p.name, code: p.iso3 }")
            .sort("p => p.country")
        println(query.text())
        query.execute(null, Array<Row>::class.java).forEach { println("${it.code} ${it.country}") }

        // the first country that starts with a letter, with its states that start with B
        val first = countries.query()
            .filter("p => p.name.startsWith(letter)")
            .include("p => p.states.filter(s => s.name.startsWith('B'))")
            .sort("p => p.name")
            .first(mapOf("letter" to "B")) ?: error("no country that starts with B")
        println("${first.name}: ${first.states?.size ?: 0} states that start with B")

        // delete everything
        StateRepository(client).query().deleteAll(null)
        println("countries deleted: ${countries.query().deleteAll(null)}")
    }
}

class Row(var country: String? = null, var code: String? = null)
