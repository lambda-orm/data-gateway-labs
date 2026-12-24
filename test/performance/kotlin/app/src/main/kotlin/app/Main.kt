// Runs one query of raw/cases.json (the variable CASE) with the client of Java, from Kotlin: each execution reads its rows
// into classes, and writes its time, its rows and a checksum. The last line has the memory and the CPU of the process
package app

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.node.ObjectNode
import io.github.lambdaorm.gateway.GatewayClient
import io.github.lambdaorm.gateway.GatewayException
import io.github.lambdaorm.gateway.GatewayOptions
import java.io.File
import java.time.Duration
import java.util.Date

class LineItem {
    var orderKey = 0
    var partKey = 0
    var suppKey = 0
    var lineNumber = 0
    var quantity = 0.0
    var extendedPrice = 0.0
    var discount = 0.0
    var tax = 0.0
    var returnFlag = ""
    var lineStatus = ""
    lateinit var shipDate: Date
    lateinit var commitDate: Date
    lateinit var receiptDate: Date
    var shipInstruct = ""
    var shipMode = ""
    var remark = ""
}

class LinePrice {
    var orderKey = 0
    var lineNumber = 0
    var extendedPrice = 0.0
}

class Customer {
    var custKey = 0
    var name = ""
    var address = ""
    var nationKey = 0
    var phone = ""
    var acctBal = 0.0
    var mktSegment = ""
    var remark = ""
}

class Order {
    var orderKey = 0
    var custKey = 0
    var orderStatus = ""
    var totalPrice = 0.0
    lateinit var orderDate: Date
    var orderPriority = ""
    var clerk = ""
    var shipPriority = 0
    var remark = ""
    lateinit var customer: Customer
    var lineItems: List<LineItem> = emptyList()
}

class Pricing {
    var returnFlag = ""
    var lineStatus = ""
    var sumQty = 0.0
    var sumBase = 0.0
    var sumDisc = 0.0
    var sumCharge = 0.0
    var avgQty = 0.0
    var avgPrice = 0.0
    var avgDisc = 0.0
    var orders = 0
}

const val RAW = "/results/raw"
val json = ObjectMapper()

fun millis(start: Long) = (System.nanoTime() - start) / 1e6

fun <T> GatewayClient.read(test: JsonNode, type: Class<T>, list: Class<Array<T>>, value: (T) -> Double): ObjectNode {
    val line = json.createObjectNode().putNull("error")
    val query = test["query"].asText()
    val data: JsonNode? = test["data"]
    val start = System.nanoTime()
    var first: Double? = null
    var rows = 0
    var checksum = 0.0
    fun take(batch: List<T>) {
        first = first ?: millis(start)
        rows += batch.size
        batch.forEach { checksum += value(it) }
    }
    try {
        if (test["operation"].asText() == "stream") {
            stream(query, data, null).use { stream -> generateSequence { stream.nextBatch(type) }.forEach { take(it) } }
        } else {
            take(execute(query, data, null, list).asList())
        }
    } catch (e: GatewayException) {
        line.putObject("error").put("code", e.code().text()).put("message", e.message)
    }
    return line.put("ms", millis(start)).put("firstMs", first).put("rows", rows).put("checksum", checksum)
}

fun GatewayClient.run(test: JsonNode) = when (test["shape"].asText()) {
    "flat" -> read(test, LineItem::class.java, Array<LineItem>::class.java) { it.extendedPrice }
    "narrow" -> read(test, LinePrice::class.java, Array<LinePrice>::class.java) { it.extendedPrice }
    "nested" -> read(test, Order::class.java, Array<Order>::class.java) { o -> o.customer.acctBal + o.lineItems.sumOf { it.extendedPrice } }
    else -> read(test, Pricing::class.java, Array<Pricing>::class.java) { it.sumCharge }
}

fun number(path: String, pattern: String) = Regex(pattern).find(File(path).readText())!!.groupValues[1].toDouble()

fun write(line: ObjectNode) = File("$RAW/results.jsonl").appendText("$line\n")

fun main() {
    val id = System.getenv("CASE")
    val test = json.readTree(File("$RAW/cases.json")).first { it["id"].asText() == id }
    val options = GatewayOptions.builder().apiKey(System.getenv("DATA_GATEWAY_API_KEY")).timeout(Duration.ofMinutes(10)).build()
    GatewayClient.connect(System.getenv("DATA_GATEWAY_URL"), options).use { client ->
        val start = System.nanoTime()
        var line = client.run(test) // the warm-up
        for (run in 1..test["repeat"].asInt()) {
            if (!line.hasNonNull("error")) line = client.run(test)
            write(line.put("id", id).put("run", run))
            if (line.hasNonNull("error")) break
        }
        write(
            json.createObjectNode().put("id", id).put("end", true).put("workMs", millis(start))
                .put("peakKb", number("/proc/self/status", "VmHWM:\\s+(\\d+)"))
                .put("cpuMs", number("/sys/fs/cgroup/cpu.stat", "usage_usec (\\d+)") / 1000),
        )
    }
}
