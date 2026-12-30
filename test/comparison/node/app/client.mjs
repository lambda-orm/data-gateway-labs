// λORM with its client: the query of λORM, as it is in the case. Its rows are plain objects
import { connect } from '@lambdaorm/data-gateway-client-node'

export async function open () {
	const client = await connect(process.env.DATA_GATEWAY_URL, { apiKey: process.env.DATA_GATEWAY_API_KEY, timeout: 600000 })
	let requests = 0
	const data = (query, key) => key === null ? { ...query.data } : { ...query.data, key }
	return {
		read (query, key) { requests++; return client.execute(query.query, data(query, key)) },
		stream (query) { requests++; return client.streamBatches(query.query, data(query, null)) },
		trips: () => requests,
		close: () => client.close()
	}
}
