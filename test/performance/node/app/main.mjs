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
	}
}
class LinePrice {
	constructor (r) { this.orderKey = r.orderKey; this.lineNumber = r.lineNumber; this.extendedPrice = r.extendedPrice }
}
class Customer {
	constructor (r) {
		this.custKey = r.custKey; this.name = r.name; this.address = r.address; this.nationKey = r.nationKey
		this.phone = r.phone; this.acctBal = r.acctBal; this.mktSegment = r.mktSegment; this.remark = r.remark
	}
}
class Order {
	constructor (r) {
		this.orderKey = r.orderKey; this.custKey = r.custKey; this.orderStatus = r.orderStatus; this.totalPrice = r.totalPrice
		this.orderDate = new Date(r.orderDate); this.orderPriority = r.orderPriority; this.clerk = r.clerk
		this.shipPriority = r.shipPriority; this.remark = r.remark
		this.customer = new Customer(r.customer); this.lineItems = r.lineItems.map(l => new LineItem(l))
	}
}
class Pricing {
	constructor (r) { Object.assign(this, r) }
}
const SHAPES = {
	flat: [LineItem, l => l.extendedPrice],
	narrow: [LinePrice, l => l.extendedPrice],
	nested: [Order, o => o.lineItems.reduce((sum, l) => sum + l.extendedPrice, o.customer.acctBal)],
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
