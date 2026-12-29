// Runs one case of raw/cases.json (the variable CASE) with its variant: client, prisma or typeorm.
// The same steps as the programs of the other languages: a warm-up, the executions, and a line of JSON for each one
import { appendFileSync, readFileSync } from 'node:fs'

const RAW = '/results/raw'
// the JIT needs executions before the times are the ones of a program that is already running
const [WARM_RUNS, WARM_MS, WARM_MOST_MS] = [5, 5000, 20000]
const QUICK = process.env.QUICK === '1'

const total = (rows, value) => { let sum = 0; for (const row of rows ?? []) sum += value(row); return sum }
const line = l => l.extendedPrice
/** What says that the rows are the right ones: a value of each level */
const VALUES = {
	find: o => o.totalPrice, order: o => o.totalPrice, line, stream: line, price: line, detail: line, partLine: line,
	orderCustomer: o => o.totalPrice + o.customer.acctBal,
	orderLines: o => o.totalPrice + total(o.lineItems, line),
	orderFull: o => o.totalPrice + o.customer.acctBal + total(o.lineItems, line),
	chain: l => l.extendedPrice + l.order.totalPrice + l.order.customer.acctBal + l.order.customer.nation.region.regionKey +
		l.part.retailPrice + l.supplier.acctBal + l.supplier.nation.region.regionKey,
	tree: c => c.acctBal + c.nation.region.regionKey + total(c.orders, o => o.totalPrice +
		total(o.lineItems, l => l.extendedPrice + l.part.retailPrice + l.supplier.acctBal)),
	deep: s => s.acctBal + total(s.lineItems, l => l.extendedPrice + l.part.retailPrice + l.order.totalPrice +
		l.order.customer.acctBal + l.order.customer.nation.region.regionKey),
	top: t => t.revenue, pricing: p => p.sumCharge, nation: n => n.total + n.lines,
	customerTotal: c => c.total + c.orders, status: s => s.total + s.orders
}

const test = JSON.parse(readFileSync(`${RAW}/cases.json`, 'utf8')).find(c => c.id === process.env.CASE)
const write = (row) => appendFileSync(`${RAW}/results.jsonl`, JSON.stringify({ id: test.id, ...row }) + '\n')
const number = (path, pattern) => Number(pattern.exec(readFileSync(path, 'utf8'))[1])
/** The CPU that the container has used, in milliseconds */
const cpu = () => number('/sys/fs/cgroup/cpu.stat', /usage_usec (\d+)/) / 1000
/** The nth key of the orders of TPC-H, that uses 8 of each 32: 1 to 7, 32 to 39, 64 to 71… */
const orderKey = n => Math.floor(n / 8) * 32 + n % 8
const at = (sorted, p) => sorted.length ? sorted[Math.max(0, Math.ceil(sorted.length * p) - 1)] : 0

async function read (reader, query, key, result) {
	const value = VALUES[query.shape]
	if (query.shape === 'stream') {
		for await (const batch of reader.stream(query)) for (const row of batch) { result.rows++; result.checksum += value(row) }
		return
	}
	for (const row of await reader.read(query, key)) { result.rows++; result.checksum += value(row) }
}

async function execute (reader) {
	const result = { rows: 0, checksum: 0 }
	if (test.keys) for (let i = 1; i <= test.keys; i++) await read(reader, test, orderKey(i), result)
	else await read(reader, test, null, result)
	return result
}

function end (start, executions, cpuEachMs, trips) {
	write({ end: true, workMs: performance.now() - start, executions, cpuEachMs, trips,
		peakKb: number('/proc/self/status', /VmHWM:\s+(\d+)/), cpuMs: cpu() })
}

async function timed (reader) {
	const start = performance.now()
	const warm = () => performance.now() - start
	let executions = 0
	while (executions < 1 || (!QUICK && warm() < WARM_MOST_MS && (executions < WARM_RUNS || warm() < WARM_MS))) {
		await execute(reader)
		executions++
	}
	const [used, trips, repeat] = [cpu(), reader.trips(), QUICK ? 1 : test.repeat]
	for (let run = 1; run <= repeat; run++) {
		const begin = performance.now()
		const result = await execute(reader)
		const ms = performance.now() - begin
		write({ run, error: null, ms, firstMs: ms, ...result })
	}
	end(start, executions + repeat, (cpu() - used) / repeat, (reader.trips() - trips) / repeat)
}

async function load (reader, seconds, calls, expected) {
	const all = { times: [], wrong: 0, failed: 0, error: null }
	const start = performance.now()
	await Promise.all(Array.from({ length: test.threads }, async (_, t) => {
		// each caller begins at another call. 7 and the calls have no common divisor
		for (let i = Math.floor(t * calls.length / test.threads); performance.now() - start < seconds * 1000; i++) {
			const n = i * 7 % calls.length
			const result = { rows: 0, checksum: 0 }
			const begin = performance.now()
			try {
				await read(reader, calls[n].query, calls[n].key, result)
				if (Math.abs(result.checksum - expected[n].checksum) > 1e-6 * Math.max(1, Math.abs(expected[n].checksum))) all.wrong++
			} catch (error) {
				all.failed++
				all.error = { code: error.code ?? error.name, message: String(error.message) }
			}
			all.times.push(performance.now() - begin)
		}
	}))
	all.ms = performance.now() - start
	return all
}

/** A process of Node has one thread: the threads of the case are calls at the same time */
async function concurrent (reader) {
	const start = performance.now()
	const calls = []
	for (let i = 1; i <= test.keys; i++) {
		for (const query of test.operations) calls.push({ query, key: query.key === 'order' ? orderKey(i) : 3 * (i - 1) + 1 })
	}
	// each call once: their total is compared with the one of DuckDB, and each later call with its own
	const expected = calls.map(() => ({ rows: 0, checksum: 0 }))
	let next = 0
	await Promise.all(Array.from({ length: test.threads }, async () => {
		while (next < calls.length) { const n = next++; await read(reader, calls[n].query, calls[n].key, expected[n]) }
	}))
	const warm = (await load(reader, QUICK ? 1 : test.warmSeconds, calls, expected)).times.length
	const [used, trips] = [cpu(), reader.trips()]
	const { times, wrong, failed, error, ms } = await load(reader, QUICK ? 1 : test.seconds, calls, expected)
	const spent = cpu() - used
	times.sort((a, b) => a - b)
	write({ run: 1, error, ms: at(times, 0.5), firstMs: at(times, 0.5), rows: total(expected, e => e.rows), checksum: total(expected, e => e.checksum),
		calls: times.length, callsPerSecond: times.length / ms * 1000, wrong, failed, p50: at(times, 0.5), p95: at(times, 0.95), p99: at(times, 0.99),
		programCores: spent / ms })
	end(start, calls.length + warm + times.length, spent / times.length, (reader.trips() - trips) / times.length)
}

try {
	const reader = await (await import(`./${test.variant}.mjs`)).open()
	await (test.threads ? concurrent(reader) : timed(reader))
	await reader.close()
} catch (error) {
	write({ run: 1, ms: 0, error: { code: error.code ?? error.name, message: String(error.message) } })
}
