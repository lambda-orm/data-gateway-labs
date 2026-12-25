// Runs one query of raw/cases.json (the variable CASE): each execution makes objects of a class with its rows, and
// writes its time, its rows and a checksum. The last line has the memory and the CPU of the whole process
import { appendFileSync, readFileSync } from 'node:fs'
import { connect } from '@lambdaorm/data-gateway-client-node'

class LineItem {
	constructor (r) {
		this.orderKey = r.orderKey; this.partKey = r.partKey; this.suppKey = r.suppKey; this.lineNumber = r.lineNumber
		this.quantity = r.quantity; this.extendedPrice = r.extendedPrice; this.discount = r.discount; this.tax = r.tax
		this.returnFlag = r.returnFlag; this.lineStatus = r.lineStatus
		this.shipDate = new Date(r.shipDate); this.commitDate = new Date(r.commitDate); this.receiptDate = new Date(r.receiptDate)
		this.shipInstruct = r.shipInstruct; this.shipMode = r.shipMode; this.remark = r.remark
		if (r.order) this.order = new Order(r.order)
		if (r.part) this.part = new Part(r.part)
		if (r.supplier) this.supplier = new Supplier(r.supplier)
	}
}
class LinePrice {
	constructor (r) { this.orderKey = r.orderKey; this.lineNumber = r.lineNumber; this.extendedPrice = r.extendedPrice }
}
class Customer {
	constructor (r) {
		this.custKey = r.custKey; this.name = r.name; this.address = r.address; this.nationKey = r.nationKey
		this.phone = r.phone; this.acctBal = r.acctBal; this.mktSegment = r.mktSegment; this.remark = r.remark
		if (r.nation) this.nation = new Nation(r.nation)
		if (r.orders) this.orders = r.orders.map(o => new Order(o))
	}
}
class Order {
	constructor (r) {
		this.orderKey = r.orderKey; this.custKey = r.custKey; this.orderStatus = r.orderStatus; this.totalPrice = r.totalPrice
		this.orderDate = new Date(r.orderDate); this.orderPriority = r.orderPriority; this.clerk = r.clerk
		this.shipPriority = r.shipPriority; this.remark = r.remark
		if (r.customer) this.customer = new Customer(r.customer)
		if (r.lineItems) this.lineItems = r.lineItems.map(l => new LineItem(l))
	}
}
class Region {
	constructor (r) { this.regionKey = r.regionKey; this.name = r.name; this.remark = r.remark }
}
class Nation {
	constructor (r) {
		this.nationKey = r.nationKey; this.name = r.name; this.regionKey = r.regionKey; this.remark = r.remark
		if (r.region) this.region = new Region(r.region)
	}
}
class Part {
	constructor (r) {
		this.partKey = r.partKey; this.name = r.name; this.mfgr = r.mfgr; this.brand = r.brand; this.type = r.type
		this.partSize = r.partSize; this.container = r.container; this.retailPrice = r.retailPrice; this.remark = r.remark
	}
}
class Supplier {
	constructor (r) {
		this.suppKey = r.suppKey; this.name = r.name; this.address = r.address; this.nationKey = r.nationKey
		this.phone = r.phone; this.acctBal = r.acctBal; this.remark = r.remark
		if (r.nation) this.nation = new Nation(r.nation)
	}
}
// the rows with only some columns, or with the totals of a relation: a relation without rows does not come
class Named {
	constructor (r) { this.name = r.name; if (r.region) this.region = new Named(r.region) }
}
class Group {
	constructor (r) { this.name = r.name; this.lines = r.lines; this.total = r.total }
}
class BriefLine {
	constructor (r) { this.quantity = r.quantity; this.extendedPrice = r.extendedPrice; this.part = new Named(r.part); this.supplier = new Named(r.supplier) }
}
class BriefOrder {
	constructor (r) {
		this.orderDate = new Date(r.orderDate); this.totalPrice = r.totalPrice
		this.lineItems = (r.lineItems ?? []).map(l => new BriefLine(l))
	}
}
class BriefCustomer {
	constructor (r) {
		this.name = r.name; this.acctBal = r.acctBal; this.nation = new Named(r.nation)
		this.orders = (r.orders ?? []).map(o => new BriefOrder(o))
	}
}
class YearTotal {
	constructor (r) { this.year = r.year; this.orders = r.orders; this.total = r.total }
}
class CustomerYears {
	constructor (r) { this.custKey = r.custKey; this.name = r.name; this.orders = (r.orders ?? []).map(o => new YearTotal(o)) }
}
class OrderModes {
	constructor (r) { this.orderKey = r.orderKey; this.totalPrice = r.totalPrice; this.lineItems = (r.lineItems ?? []).map(l => new Group(l)) }
}
class CustomerModes {
	constructor (r) { this.custKey = r.custKey; this.name = r.name; this.orders = (r.orders ?? []).map(o => new OrderModes(o)) }
}
class SupplierBrands {
	constructor (r) {
		this.suppKey = r.suppKey; this.name = r.name; this.nation = new Named(r.nation)
		this.lineItems = (r.lineItems ?? []).map(l => new Group(l))
	}
}
class NationTotals {
	constructor (r) {
		this.name = r.name; this.customers = (r.customers ?? []).map(c => new Group(c))
		this.suppliers = (r.suppliers ?? []).map(s => new Group(s))
	}
}
class RegionTotals {
	constructor (r) { this.name = r.name; this.nations = (r.nations ?? []).map(n => new NationTotals(n)) }
}
class Pricing {
	constructor (r) { Object.assign(this, r) }
}
const total = (rows, value) => (rows ?? []).reduce((sum, row) => sum + value(row), 0)
const group = g => g.lines + g.total
const SHAPES = {
	flat: [LineItem, l => l.extendedPrice],
	narrow: [LinePrice, l => l.extendedPrice],
	nested: [Order, o => o.lineItems.reduce((sum, l) => sum + l.extendedPrice, o.customer.acctBal)],
	chain: [LineItem, l => l.extendedPrice + l.order.totalPrice + l.order.customer.acctBal + l.order.customer.nation.region.regionKey +
		l.part.retailPrice + l.supplier.acctBal + l.supplier.nation.region.regionKey],
	tree: [Customer, c => c.acctBal + (c.nation?.region.regionKey ?? 0) + total(c.orders, o => o.totalPrice +
		total(o.lineItems, l => l.extendedPrice + (l.part?.retailPrice ?? 0) + (l.supplier?.acctBal ?? 0)))],
	brief: [BriefCustomer, c => c.acctBal + total(c.orders, o => o.totalPrice + total(o.lineItems, l => l.extendedPrice))],
	years: [CustomerYears, c => total(c.orders, o => o.orders + o.total)],
	modes: [CustomerModes, c => total(c.orders, o => o.totalPrice + total(o.lineItems, group))],
	brands: [SupplierBrands, s => total(s.lineItems, group)],
	regions: [RegionTotals, r => total(r.nations, n => total(n.customers, group) + total(n.suppliers, group))],
	aggregate: [Pricing, p => p.sumCharge]
}

const RAW = '/results/raw'
const test = JSON.parse(readFileSync(`${RAW}/cases.json`, 'utf8')).find(c => c.id === process.env.CASE)
const [Type, value] = SHAPES[test.shape]
const write = line => appendFileSync(`${RAW}/results.jsonl`, JSON.stringify({ id: test.id, ...line }) + '\n')
const client = await connect(process.env.DATA_GATEWAY_URL, { apiKey: process.env.DATA_GATEWAY_API_KEY, timeout: 600000 })

async function execute () {
	const start = performance.now()
	const line = { ms: 0, firstMs: null, rows: 0, checksum: 0, error: null }
	try {
		if (test.operation === 'stream') {
			for await (const batch of client.streamBatches(test.query, test.data)) {
				const rows = batch.map(r => new Type(r))
				line.firstMs ??= performance.now() - start
				line.rows += rows.length
				for (const row of rows) line.checksum += value(row)
			}
		} else {
			const rows = (await client.execute(test.query, test.data)).map(r => new Type(r))
			line.firstMs = performance.now() - start
			line.rows = rows.length
			for (const row of rows) line.checksum += value(row)
		}
	} catch (error) {
		line.error = { code: error.code ?? 'unknown', message: String(error.message) }
	}
	line.ms = performance.now() - start
	return line
}

const start = performance.now()
let line = await execute() // the warm-up
for (let run = 1; run <= test.repeat; run++) {
	if (!line.error) line = await execute()
	write({ run, ...line })
	if (line.error) break
}
const peakKb = Number(/VmHWM:\s+(\d+)/.exec(readFileSync('/proc/self/status', 'utf8'))[1])
const cpuMs = Number(/usage_usec (\d+)/.exec(readFileSync('/sys/fs/cgroup/cpu.stat', 'utf8'))[1]) / 1000
write({ end: true, workMs: performance.now() - start, peakKb, cpuMs })
await client.close()
