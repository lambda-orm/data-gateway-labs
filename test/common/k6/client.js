// What the scripts of k6 share: the calls to the gateway by REST, and their errors by code
import http from 'k6/http'
import { Counter } from 'k6/metrics'

const HEADERS = { 'content-type': 'application/json', 'x-api-key': __ENV.DATA_GATEWAY_API_KEY }
// a metric of k6 has to exist before the test starts: one for each code of the gateway
const CODES = ['invalid', 'unauthorized', 'forbidden', 'not_found', 'conflict', 'unique', 'foreign_key', 'not_null', 'check',
	'too_large', 'too_many', 'timeout', 'unavailable', 'internal', 'network', 'other']
const errors = Object.fromEntries(CODES.map(code => [code, new Counter(`error_${code}`)]))

function codeOf (response) {
	if (response.status === 0) return response.error_code === 1050 ? 'timeout' : 'network'
	let body = {}
	try { body = response.json() || {} } catch { /* the balancer answers in HTML */ }
	if (CODES.includes(body.category)) return body.category
	return { 429: 'too_many', 502: 'network', 503: 'unavailable', 504: 'timeout', 500: 'internal' }[response.status] || 'other'
}

/** Sends a query, or a script: {ok, code, ms, response} */
export function call (path, body) {
	const response = http.post(`${__ENV.DATA_GATEWAY_URL}/${path}`, JSON.stringify(body), { headers: HEADERS, timeout: '10s' })
	const ok = response.status === 200 || response.status === 201
	return { ok, code: ok ? null : codeOf(response), ms: response.timings.duration, response }
}

/** Counts an error, and leaves it in the log with its time */
export function fail (name, result) {
	errors[result.code].add(1)
	console.error(JSON.stringify({ time: Date.now(), query: name, code: result.code, status: result.response.status,
		message: String(result.response.error || result.response.body).slice(0, 300) }))
}

/** {code: how many} of the summary of k6 */
export function errorsOf (metrics) {
	return Object.fromEntries(CODES.filter(code => metrics[`error_${code}`]).map(code => [code, metrics[`error_${code}`].values.count]))
}
