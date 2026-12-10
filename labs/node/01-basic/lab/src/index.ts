import { connect } from '@lambdaorm/data-gateway-client-node'
import { Countries, States } from './countries/domain/model'
import fs from 'fs'

;(async () => {
	// Connect to the schema lab of the gateway, with the API key of the .env
	const client = await connect('http://localhost:9291/lab', { apiKey: process.env.LAB_API_KEY })
	try {
		// The countries of data.json, with their states
		const data = JSON.parse(fs.readFileSync('data.json', 'utf-8'))
		await client.execute(() => Countries.bulkInsert().include(p => p.states), data)
		// The states of Argentina whose name starts with C
		const result = await client.execute(() => Countries.filter(p => p.iso3 === 'ARG')
			.include(p => p.states.map(p => p.name).filter(p => p.name.startsWith('C'))))
		console.log(JSON.stringify(result, null, 2))
		// Delete all the records
		await client.execute(() => States.deleteAll())
		await client.execute(() => Countries.deleteAll())
	} catch (error) {
		console.error(error)
	} finally {
		await client.close()
	}
})()
