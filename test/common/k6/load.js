// A step of load: VUS callers during SECONDS, each one with a query at a time of the mix MIX. It writes raw/OUT.json
import exec from 'k6/execution'
import { Trend, Rate, Counter } from 'k6/metrics'
import { call, errorsOf, fail } from './client.js'

const vus = Number(__ENV.VUS), seconds = Number(__ENV.SECONDS), step = Number(__ENV.STEP), orders = Math.floor(1500000 * Number(__ENV.SF))
const random = max => 1 + Math.floor(Math.random() * max)
// TPC-H uses 8 of each 32 keys: 1 to 7 and 32
const orderKey = () => (random(orders / 8) - 1) * 32 + random(7)
// 20 customers one after the other
const customers = () => {
	const from = random(orders / 10 - 20)
	return { from, to: from + 20 }
}

const READS = {
	byKey: () => ['Orders.filter(p => p.orderKey == key)', { key: orderKey() }],
	page: () => ['Customers.filter(p => p.nationKey == nation).sort(p => desc(p.acctBal)).page(page, 20)', { nation: random(25) - 1, page: random(5) }],
	include: () => {
		const from = orderKey()
		return ['Orders.filter(p => p.orderKey >= from && p.orderKey < to).include(p => [p.customer, p.lineItems])', { from, to: from + 32 }]
	},
	aggregate: () => {
		const from = orderKey()
		return ['LineItems.filter(p => p.orderKey >= from && p.orderKey < to).map(p => ({ flag: p.returnFlag, lines: count(1), price: sum(p.extendedPrice) }))',
			{ from, to: from + 400 }]
	}
}
// the mix includes: relations of several levels, with filters, with some columns and with totals
const INCLUDES = {
	// a customer with its nation and region, and its orders with their lines, each one with its part and its supplier
	tree: () => ['Customers.filter(p => p.custKey == key).include(p => [p.nation.include(n => n.region), p.orders.include(o => o.lineItems.include(l => [l.part, l.supplier]))])',
		{ key: random(orders / 10) }],
	brief: () => ['Customers.filter(p => p.custKey >= from && p.custKey < to).include(p => [p.nation.map(n => n.name), p.orders.include(o => o.lineItems.include(l => l.part.map(t => t.name)).map(l => [l.quantity, l.extendedPrice])).map(o => [o.orderDate, o.totalPrice])]).map(p => [p.name, p.acctBal])',
		customers()],
	filtered: () => ['Customers.filter(p => p.custKey >= from && p.custKey < to).include(p => p.orders.filter(o => o.orderStatus == status).include(o => o.lineItems.filter(l => l.returnFlag == flag && l.quantity >= 30)))',
		{ ...customers(), status: 'F', flag: 'R' }],
	grouped: () => ['Customers.filter(p => p.custKey >= from && p.custKey < to).include(p => p.orders.map(o => ({ year: year(o.orderDate), orders: count(1), total: sum(o.totalPrice) })).sort(o => o.year)).map(p => [p.custKey, p.name])',
		customers()]
}
const WRITES = {
	insert: key => ['Orders.insert().include(p => p.lineItems)', {
		orderKey: key, custKey: 1, orderStatus: 'O', totalPrice: 300, orderDate: '1998-01-01', orderPriority: '1-URGENT',
		clerk: 'k6', shipPriority: 0, remark: 'test',
		lineItems: [1, 2, 3].map(lineNumber => ({
			orderKey: key, partKey: 1, suppKey: 2, lineNumber, quantity: 1, extendedPrice: 100, discount: 0, tax: 0, returnFlag: 'N',
			lineStatus: 'O', shipDate: '1998-01-02', commitDate: '1998-01-03', receiptDate: '1998-01-04', shipInstruct: 'NONE',
			shipMode: 'MAIL', remark: 'test'
		}))
	}],
	update: key => ['Orders.updateAll(p => ({ totalPrice: price })).filter(p => p.orderKey == key)', { key, price: random(1000) }],
	delete: key => ['LineItems.delete().filter(p => p.orderKey == key)', { key }]
}
// what part of the calls are writes
const WRITE_SHARE = { reads: 0, mixed: 0.2, writes: 1, includes: 0 }[__ENV.MIX]
const QUERIES = __ENV.MIX === 'includes' ? INCLUDES : READS

const names = [...Object.keys(QUERIES), ...Object.keys(WRITES)]
const durations = Object.fromEntries(names.map(name => [name, new Trend(`duration_${name}`)]))
const duration = new Trend('duration'), failed = new Rate('failed'), done = new Counter('done')

export const options = {
	scenarios: { load: { executor: 'constant-vus', vus, duration: `${seconds}s`, gracefulStop: '10s' } },
	summaryTrendStats: ['med', 'p(95)', 'p(99)', 'max', 'count'],
	discardResponseBodies: false
}

// each caller inserts an order, changes it and deletes its lines; then the next one, with a key nobody else has
let written = 0
export default function () {
	let name, query, data
	if (Math.random() < WRITE_SHARE) {
		name = ['insert', 'update', 'delete'][written % 3]
		const key = 1000000000 + step * 30000000 + exec.vu.idInTest * 30000 + Math.floor(written / 3) % 30000;
		[query, data] = WRITES[name](key)
		written++
	} else {
		name = Object.keys(QUERIES)[random(4) - 1];
		[query, data] = QUERIES[name]()
	}
	const result = call('execute', { query, data })
	failed.add(!result.ok)
	if (result.ok) {
		done.add(1)
		duration.add(result.ms)
		durations[name].add(result.ms)
	} else {
		fail(name, result)
		// an insert that failed leaves nothing to change: the next order
		if (name === 'insert') written += 2
	}
}

export function handleSummary ({ metrics, state }) {
	const times = metric => metric && metric.values.count
		? { calls: metric.values.count, p50: metric.values.med, p95: metric.values['p(95)'], p99: metric.values['p(99)'], max: metric.values.max }
		: null
	return {
		[`/results/raw/${__ENV.OUT}.json`]: JSON.stringify({
			vus, seconds: state.testRunDurationMs / 1000, done: metrics.done ? metrics.done.values.count : 0,
			failed: metrics.failed ? metrics.failed.values.rate : 1, duration: times(metrics.duration), errors: errorsOf(metrics),
			queries: Object.fromEntries(names.map(name => [name, times(metrics[`duration_${name}`])]).filter(([, value]) => value))
		})
	}
}
