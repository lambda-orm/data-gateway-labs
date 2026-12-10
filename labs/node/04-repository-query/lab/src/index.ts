import { connect } from '@lambdaorm/data-gateway-client-node'
import { CountryRepository } from './countries/domain/repositoryCountry'
import { StateRepository } from './countries/domain/repositoryState'
import fs from 'fs'

;(async () => {
	const client = await connect('http://localhost:9291/lab', { apiKey: process.env.LAB_API_KEY })
	try {
		const countries = new CountryRepository(client)
		const data = JSON.parse(fs.readFileSync('data.json', 'utf-8'))
		// a query of the repository, built by its clauses: the countries with their states
		await countries.query().bulkInsert().include(p => p.states).execute(data)
		// the countries that start with A, as country and code, sorted
		const result = await countries.query()
			.filter(p => p.name.startsWith('A'))
			.map(p => ({ country: p.name, code: p.iso3 }))
			.sort(p => p.country)
			.execute({})
		console.log(JSON.stringify(result, null, 2))
		// delete everything
		await new StateRepository(client).query().deleteAll().execute({})
		await countries.query().deleteAll().execute({})
	} catch (error) {
		console.error(error)
	} finally {
		await client.close()
	}
})()
