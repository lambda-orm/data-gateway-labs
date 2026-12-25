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
    var order: Order? = null
    var part: Part? = null
    var supplier: Supplier? = null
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
    var nation: Nation? = null
    var orders: List<Order> = emptyList()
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
    var customer: Customer? = null
    var lineItems: List<LineItem> = emptyList()
}

class Region {
    var regionKey = 0
    var name = ""
    var remark = ""
}

class Nation {
    var nationKey = 0
    var name = ""
    var regionKey = 0
    var remark = ""
    var region: Region? = null
}

class Part {
    var partKey = 0
    var name = ""
    var mfgr = ""
    var brand = ""
    var type = ""
    var partSize = 0
    var container = ""
    var retailPrice = 0.0
    var remark = ""
}

class Supplier {
    var suppKey = 0
    var name = ""
    var address = ""
    var nationKey = 0
    var phone = ""
    var acctBal = 0.0
    var remark = ""
    var nation: Nation? = null
}

// the rows with only some columns, or with the totals of a relation: a relation without rows stays empty
class Named {
    var name = ""
    var region: Named? = null
}

class Group {
    var name = ""
    var lines = 0
    var total = 0.0
}

class BriefLine {
    var quantity = 0.0
    var extendedPrice = 0.0
    var part: Named? = null
    var supplier: Named? = null
}

class BriefOrder {
    lateinit var orderDate: Date
    var totalPrice = 0.0
    var lineItems: List<BriefLine> = emptyList()
}

class BriefCustomer {
    var name = ""
    var acctBal = 0.0
    var nation: Named? = null
    var orders: List<BriefOrder> = emptyList()
}

class YearTotal {
    var year = 0
    var orders = 0
    var total = 0.0
}

class CustomerYears {
    var custKey = 0
    var name = ""
    var orders: List<YearTotal> = emptyList()
}

class OrderModes {
    var orderKey = 0
    var totalPrice = 0.0
    var lineItems: List<Group> = emptyList()
}

class CustomerModes {
    var custKey = 0
    var name = ""
    var orders: List<OrderModes> = emptyList()
}

class SupplierBrands {
    var suppKey = 0
    var name = ""
    var nation: Named? = null
    var lineItems: List<Group> = emptyList()
}

class NationTotals {
    var name = ""
    var customers: List<Group> = emptyList()
    var suppliers: List<Group> = emptyList()
}

class RegionTotals {
    var name = ""
    var nations: List<NationTotals> = emptyList()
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

fun groups(rows: List<Group>) = rows.sumOf { it.lines + it.total }

fun Nation?.regionValue() = this?.region?.regionKey?.toDouble() ?: 0.0

fun GatewayClient.run(test: JsonNode) = when (test["shape"].asText()) {
    "flat" -> read(test, LineItem::class.java, Array<LineItem>::class.java) { it.extendedPrice }
    "narrow" -> read(test, LinePrice::class.java, Array<LinePrice>::class.java) { it.extendedPrice }
    "nested" -> read(test, Order::class.java, Array<Order>::class.java) { o -> o.customer!!.acctBal + o.lineItems.sumOf { it.extendedPrice } }
    "chain" -> read(test, LineItem::class.java, Array<LineItem>::class.java) { l ->
        val customer = l.order!!.customer!!
        l.extendedPrice + l.order!!.totalPrice + customer.acctBal + customer.nation.regionValue() +
            l.part!!.retailPrice + l.supplier!!.acctBal + l.supplier!!.nation.regionValue()
    }
    "tree" -> read(test, Customer::class.java, Array<Customer>::class.java) { c ->
        c.acctBal + c.nation.regionValue() + c.orders.sumOf { o ->
            o.totalPrice + o.lineItems.sumOf { it.extendedPrice + (it.part?.retailPrice ?: 0.0) + (it.supplier?.acctBal ?: 0.0) }
        }
    }
    "brief" -> read(test, BriefCustomer::class.java, Array<BriefCustomer>::class.java) { c ->
        c.acctBal + c.orders.sumOf { o -> o.totalPrice + o.lineItems.sumOf { it.extendedPrice } }
    }
    "years" -> read(test, CustomerYears::class.java, Array<CustomerYears>::class.java) { c -> c.orders.sumOf { it.orders + it.total } }
    "modes" -> read(test, CustomerModes::class.java, Array<CustomerModes>::class.java) { c ->
        c.orders.sumOf { it.totalPrice + groups(it.lineItems) }
    }
    "brands" -> read(test, SupplierBrands::class.java, Array<SupplierBrands>::class.java) { groups(it.lineItems) }
    "regions" -> read(test, RegionTotals::class.java, Array<RegionTotals>::class.java) { r ->
        r.nations.sumOf { groups(it.customers) + groups(it.suppliers) }
    }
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
