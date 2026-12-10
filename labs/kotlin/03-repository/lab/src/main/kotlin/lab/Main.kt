package lab

import com.fasterxml.jackson.databind.ObjectMapper
import countries.domain.Country
import countries.domain.CountryRepository
import countries.domain.State
import countries.domain.StateRepository
import io.github.lambdaorm.gateway.GatewayClient
import io.github.lambdaorm.gateway.GatewayOptions

val json = ObjectMapper()

fun main() {
    // Connect to the schema lab of the gateway, with the API key of the .env
    val options = GatewayOptions.builder().apiKey(System.getenv("LAB_API_KEY")).build()
    GatewayClient.connect("http://localhost:9291/lab", options).use { client ->
        // the repositories that dgw build generated work on the connection to the gateway
        val countries = CountryRepository(client)
        val states = StateRepository(client)

        // insert a country with its states
        val country = Country(name = "Argentina", iso3 = "ARG", states = mutableListOf(State(id = 1, name = "Bs As"), State(id = 2, name = "Cordoba")))
        countries.insert(country, "p => p.states")
        val inserted = countries.query().filter("p => p.iso3 == iso3").include("p => p.states").first(mapOf("iso3" to "ARG"))
        println(json.writeValueAsString(inserted))

        // get it, change its name and update it
        val arg = countries.query().filter("p => p.iso3 == 'ARG'").first(null) ?: error("ARG is not there")
        println("name is ${arg.name}")
        val original = arg.name
        arg.name = "${arg.name}1"
        countries.update(arg)

        // get it modified, and set its name back
        val modified = countries.query().filter("p => p.iso3 == 'ARG'").first(null) ?: error("ARG is not there")
        println("name is ${modified.name}")
        modified.name = original
        countries.update(modified)

        // delete its states and it
        states.query().filter("p => p.countryCode == 'ARG'").deleteAll(null)
        countries.delete(modified)
        println("countries left: ${countries.list().size}")
    }
}
