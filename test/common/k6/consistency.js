// Writes at the same time on the same data, spread among the replicas. It counts what the gateway confirmed: the step
// report compares it with what the database has
import exec from 'k6/execution'
import { Counter } from 'k6/metrics'
import { call, errorsOf, fail } from './client.js'

const vus = Number(__ENV.VUS), KEYS = 200, INCREMENTS = 40, TRANSACTIONS = 40
const counters = Object.fromEntries(['unique_created', 'unique_rejected', 'counter_confirmed', 'transaction_confirmed', 'transaction_rejected']
	.map(name => [name, new Counter(name)]))
const scenario = (name, iterations, startTime) => ({ executor: 'per-vu-iterations', exec: name, vus, iterations, startTime, maxDuration: '55s' })

export const options = {
	scenarios: {
		unique: scenario('unique', KEYS, '0s'),
		counter: scenario('counter', INCREMENTS, '60s'),
		transaction: scenario('transaction', TRANSACTIONS, '120s')
	}
}

/** Every caller inserts the same keys: only one wins each */
export function unique () {
	const key = 910000000 + exec.vu.iterationInScenario
	const result = call('execute', { query: 'Regions.insert()', data: { regionKey: key, name: `caller ${exec.vu.idInTest}` } })
	if (result.ok) counters.unique_created.add(1)
	else if (result.code === 'unique') counters.unique_rejected.add(1)
	else fail('unique', result)
}

/** Every caller adds 1 to the same row */
export function counter () {
	const result = call('execute', { query: 'Parts.updateAll(p => ({ partSize: p.partSize + 1 })).filter(p => p.partKey == key)', data: { key: 1 } })
	if (result.ok) counters.counter_confirmed.add(1)
	else fail('counter', result)
}

/** Every caller writes an order with 3 lines in a transaction; one of each two fails after writing */
export function transaction () {
	const fails = exec.vu.iterationInScenario % 2 === 1
	const key = 911000000 + exec.vu.idInTest * 1000 + exec.vu.iterationInScenario
	const order = {
		orderKey: key, custKey: 1, orderStatus: 'O', totalPrice: 300, orderDate: '1998-01-01', orderPriority: '1-URGENT', clerk: 'k6',
		shipPriority: 0, remark: 'test'
	}
	const lines = [1, 2, 3].map(lineNumber => ({
		orderKey: key, partKey: 1, suppKey: 2, lineNumber, quantity: 1, extendedPrice: 100, discount: 0, tax: 0, returnFlag: 'N',
		lineStatus: 'O', shipDate: '1998-01-02', commitDate: '1998-01-03', receiptDate: '1998-01-04', shipInstruct: 'NONE',
		shipMode: 'MAIL', remark: 'test'
	}))
	const script = 'orm.execute("Orders.insert()", order); orm.execute("LineItems.bulkInsert()", lines)' +
		(fails ? '; throw { status: 422, message: "fails after the writes" }' : '')
	const result = call('script', { script, data: { order, lines } })
	if (result.ok) counters.transaction_confirmed.add(1)
	else if (fails && result.response.status === 422) counters.transaction_rejected.add(1)
	else fail('transaction', result)
}

export function handleSummary ({ metrics }) {
	const counts = Object.fromEntries(Object.keys(counters).map(name => [name, metrics[name] ? metrics[name].values.count : 0]))
	return { '/results/raw/consistency.json': JSON.stringify({ vus, keys: KEYS, increments: INCREMENTS, transactions: TRANSACTIONS, ...counts, errors: errorsOf(metrics) }) }
}
