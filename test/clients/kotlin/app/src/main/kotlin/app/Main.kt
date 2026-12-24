// Runs the cases of raw/cases.json with the client of Java, from Kotlin: one line of results.jsonl per execution. It
// does not decide whether a result is right: that is the step report
package app

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.node.ObjectNode
import io.github.lambdaorm.gateway.GatewayClient
import io.github.lambdaorm.gateway.GatewayException
import io.github.lambdaorm.gateway.GatewayOptions
import io.github.lambdaorm.gateway.QueryOptions
import java.io.File
import java.io.PrintWriter
import java.time.Duration
import kotlin.math.round

const val RAW = "/results/raw"
val json = ObjectMapper()

fun GatewayClient.call(step: JsonNode): JsonNode? {
    val query = step["query"].asText()
    val data: JsonNode? = step["data"]
    return when (step["operation"].asText()) {
        "executeScript" -> executeScript(query, data, null)
        "stream" -> {
            val options = QueryOptions().batchSize(step.path("options").path("batchSize").asInt(1000))
            stream(query, data, options).use { stream ->
                json.createArrayNode().apply { generateSequence { stream.nextBatch() }.forEach { addAll(it) } }
            }
        }
        else -> execute(query, data, null)
    }
}

fun GatewayClient.run(step: JsonNode): ObjectNode {
    val line = json.createObjectNode().apply { listOf("ms", "rows", "result", "error").forEach { putNull(it) } }
    val start = System.nanoTime()
    try {
        val result = call(step)
        line.set<JsonNode>("result", result)
        if (result != null && result.isArray) line.put("rows", result.size())
    } catch (e: GatewayException) {
        line.putObject("error").put("code", e.code().text()).put("message", e.message)
    } catch (e: RuntimeException) {
        line.putObject("error").put("code", "unknown").put("message", e.toString())
    }
    return line.put("ms", round((System.nanoTime() - start) / 10_000.0) / 100)
}

val ObjectNode.failed get() = hasNonNull("error")

fun main() {
    val cases = json.readTree(File("$RAW/cases.json"))
    val options = GatewayOptions.builder().apiKey(System.getenv("DATA_GATEWAY_API_KEY")).timeout(Duration.ofMinutes(1)).build()
    GatewayClient.connect(System.getenv("DATA_GATEWAY_URL"), options).use { client ->
        PrintWriter("$RAW/results.jsonl", Charsets.UTF_8).use { results ->
            fun write(test: JsonNode, step: String, run: Int, line: ObjectNode) {
                line.set<JsonNode>("id", test["id"])
                results.println(line.put("step", step).put("run", run))
                results.flush()
            }

            fun steps(test: JsonNode, name: String): Boolean {
                var ok = true
                test.path(name).forEachIndexed { i, step ->
                    val line = client.run(step)
                    ok = ok && !line.failed
                    if (name == "setup") line.putNull("result")
                    write(test, name, i + 1, line)
                }
                return ok
            }

            cases.forEachIndexed { number, test ->
                if (steps(test, "setup")) {
                    val repeat = test.path("repeat").asInt(1)
                    // the warm-up doesn't count, unless it fails: then the case is not repeated
                    var line = if (repeat > 1) client.run(test) else null
                    for (run in 1..repeat) {
                        if (line?.failed != true) line = client.run(test)
                        write(test, "run", run, line!!)
                        if (line.failed) break
                    }
                    steps(test, "verify")
                }
                steps(test, "cleanup")
                println("[${number + 1}/${cases.size()}] ${test["id"].asText()}")
            }
        }
    }
}
