// Runs the cases of raw/cases.json with the client of Node: one line of results.jsonl per execution. It does not decide
// whether a result is right: that is the step report
import { appendFileSync, readFileSync, writeFileSync } from 'node:fs'
import { connect } from '@lambdaorm/data-gateway-client-node'

const RAW = '/results/raw'
const cases = JSON.parse(readFileSync(`${RAW}/cases.json`, 'utf8'))
writeFileSync(`${RAW}/results.jsonl`, '')
const client = await connect(process.env.DATA_GATEWAY_URL, { apiKey: process.env.DATA_GATEWAY_API_KEY, timeout: 60000 })

async function call (step) {
	switch (step.operation) {
	case 'executeScript': return client.executeScript(step.query, step.data)
	case 'stream': {
		const rows = []
		for await (const row of client.stream(step.query, step.data, step.options)) rows.push(row)
		return rows
	}
	default: return client.execute(step.query, step.data)
	}
}

async function execute (step) {
	const start = performance.now()
	const line = { ms: 0, rows: null, result: null, error: null }
	try {
		line.result = (await call(step)) ?? null
		if (Array.isArray(line.result)) line.rows = line.result.length
	} catch (error) {
		line.error = { code: error.code ?? 'unknown', message: String(error.message) }
	}
	line.ms = Math.round((performance.now() - start) * 100) / 100
	return line
}

const write = (id, step, run, line) => appendFileSync(`${RAW}/results.jsonl`, JSON.stringify({ id, step, run, ...line }) + '\n')

async function steps (id, name, list = []) {
	let ok = true
	for (const [i, step] of list.entries()) {
		const line = await execute(step)
		ok &&= !line.error
		write(id, name, i + 1, name === 'setup' ? { ...line, result: null } : line)
	}
	return ok
}

for (const [n, test] of cases.entries()) {
	if (await steps(test.id, 'setup', test.setup)) {
		const repeat = test.repeat ?? 1
		// the warm-up doesn't count, unless it fails: then the case is not repeated
		let line = repeat > 1 ? await execute(test) : null
		for (let run = 1; run <= repeat; run++) {
			if (!line?.error) line = await execute(test)
			write(test.id, 'run', run, line)
			if (line.error) break
		}
		await steps(test.id, 'verify', test.verify)
	}
	await steps(test.id, 'cleanup', test.cleanup)
	console.log(`[${n + 1}/${cases.length}] ${test.id}`)
}
await client.close()
