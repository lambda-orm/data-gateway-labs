import { connect } from '@lambdaorm/data-gateway-client-node'
import { Countries, States } from './countries/domain/model'
import fs from 'fs'

;(async () => {
	const client = await connect('http://localhost:9291/lab', { apiKey: process.env.LAB_API_KEY })
	try {
		const data = JSON.parse(fs.readFileSync('data.json', 'utf-8'))
		await client.execute(() => Countries.bulkInsert().include(p => p.states), data)

		console.log('3 countries with their states')
		let result = await client.execute(() => Countries.include(p => p.states.map(p => p.name)).sort(p => p.name).page(1, 3))
		console.log(JSON.stringify(result, null, 2))

		console.log('2 countries with some fields of their states')
		result = await client.execute(() => Countries.include(p => p.states.map(p => [p.name, p.latitude, p.longitude])).sort(p => p.name).page(1, 2))
		console.log(JSON.stringify(result, null, 2))

		console.log('The number of countries by region, as a query in text')
		result = await client.execute('Countries.map(p => { region: p.region, count: count(p.iso3) }).sort(p => desc(p.count))')
		console.log(JSON.stringify(result, null, 2))

		await client.execute(() => States.deleteAll())
		await client.execute(() => Countries.deleteAll())
	} catch (error) {
		console.error(error)
	} finally {
		await client.close()
	}
})()
