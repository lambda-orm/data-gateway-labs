package lab

import com.fasterxml.jackson.databind.ObjectMapper
import countries.domain.Country
import countries.domain.State
import io.github.lambdaorm.gateway.GatewayClient
import io.github.lambdaorm.gateway.GatewayException
import io.github.lambdaorm.gateway.GatewayOptions

val json = ObjectMapper()

fun main() {
    // Connect to the schema lab of the gateway, with the API key of the .env
    val options = GatewayOptions.builder().apiKey(System.getenv("LAB_API_KEY")).build()
    GatewayClient.connect("http://localhost:9291/lab", options).use { client ->
        val country = Country(name = "Argentina", iso3 = "ARG", states = mutableListOf(State(id = 1, name = "Bs As"), State(id = 2, name = "Cordoba")))
        // the value of a script is the one of its last statement
        val committed = client.executeScript(INSERT_AND_RENAME, mapOf("country" to country), null, Array<Country>::class.java)
        println("committed: ${json.writeValueAsString(committed)}")
        try {
            client.executeScript(INSERT_AND_FAIL, mapOf("country" to Country(name = "Brazil", iso3 = "BRA")), null)
        } catch (e: GatewayException) {
            println("rolled back: ${e.status()} ${e.message}")
        }
        println("Brazil is there: ${client.execute("Countries.filter(p => p.iso3 == 'BRA')").size() > 0}")

        // delete everything, in one script too
        client.executeScript("""orm.execute("States.deleteAll()"); orm.execute("Countries.deleteAll()")""", null, null)
    }
}

// A script of λORM: its statements run in the gateway, in one transaction. All of them are written, or none.
const val INSERT_AND_RENAME = """
    orm.execute("Countries.insert().include(p => p.states)", country);
    orm.execute("Countries.updateAll(p => ({ name: name })).filter(p => p.iso3 == iso3)", { name: "Argentina!", iso3: country.iso3 });
    orm.execute("Countries.filter(p => p.iso3 == iso3).include(p => p.states)", { iso3: country.iso3 })
"""

// a script that fails after it wrote: nothing of it stays
const val INSERT_AND_FAIL = """
    orm.execute("Countries.insert()", country);
    throw { status: 422, message: "something went wrong after the insert" }
"""
