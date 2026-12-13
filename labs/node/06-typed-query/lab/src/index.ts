import { connect, count, desc } from '@lambdaorm/data-gateway-client-node'
import { Country } from './countries/domain/model'
import { CountryRepository } from './countries/domain/repositoryCountry'
import { StateRepository } from './countries/domain/repositoryState'
import fs from 'fs'

// The variables of the queries, declared for the compiler: none of them is in the JavaScript, the lambdas keep their
// names and the gateway takes their values from the data of the query
declare const letter: string
declare const iso3: string
declare const minimum: number

;(async () => {
	const client = await connect('http://localhost:9291/lab', { apiKey: process.env.LAB_API_KEY })
	try {
		const countries = new CountryRepository(client)
		const states = new StateRepository(client)

		// The countries of data.json, with their states
		const data: Country[] = JSON.parse(fs.readFileSync('data.json', 'utf-8'))
		await countries.bulkInsert(data, p => p.states)

		// the countries that start with A, as country and code, sorted: the compiler checks every property (QryCountry)
		const byLetter = countries.query()
			.filter(p => p.name.startsWith(letter))
			.map(p => ({ country: p.name, code: p.iso3 }))
			.sort(p => p.country)
		// its text of λORM and the sentence the gateway runs: the value of letter is a variable of the data, never in the text
		console.log(byLetter.normalize())
		console.log((await byLetter.sentence()).sentence)
		const rows: { country: string, code: string }[] = await byLetter.execute({ letter: 'A' })
		for (const row of rows) console.log(row.code, row.country)

		// a country with its states that start with B: the include has its own filter and sort
		const [argentina]: Country[] = await countries.query()
			.filter(p => p.iso3 == iso3)
			.include(p => p.states.filter(s => s.name.startsWith(letter)).sort(s => s.name))
			.execute({ iso3: 'ARG', letter: 'B' })
		console.log(`${argentina.name}: ${argentina.states.length} states that start with B`)

		// the countries with more than 30 states: count, a function of λORM, in a having and in the map
		const totals: { country: string, states: number }[] = await states.query()
			.having(p => count(p.id) > minimum)
			.map(p => ({ country: p.country.name, states: count(p.id) }))
			.sort(p => desc(p.states))
			.execute({ minimum: 30 })
		for (const total of totals) console.log(total.country, total.states)

		// delete everything: deleteAll deletes the rows of its filter (none: all)
		console.log('states deleted:', await states.query().deleteAll().execute({}))
		console.log('countries deleted:', await countries.query().deleteAll().execute({}))
	} catch (error) {
		console.error(error)
		process.exitCode = 1
	} finally {
		await client.close()
	}
})()
