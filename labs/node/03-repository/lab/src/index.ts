import { connect } from '@lambdaorm/data-gateway-client-node'
import { Country } from './countries/domain/model'
import { CountryRepository } from './countries/domain/repositoryCountry'
import { StateRepository } from './countries/domain/repositoryState'

;(async () => {
	const client = await connect('http://localhost:9291/lab', { apiKey: process.env.LAB_API_KEY })
	try {
		// the repositories work on the connection to the gateway
		const countries = new CountryRepository(client)
		const states = new StateRepository(client)
		// insert a country with its states
		const country: Country = { name: 'Argentina', iso3: 'ARG', states: [{ id: 1, name: 'Bs As' }, { id: 2, name: 'Cordoba' }] }
		console.log(JSON.stringify(await countries.insert(country, p => p.states)))
		// get it, change its name and update it
		const arg = await countries.first({}, p => p.iso3 === 'ARG')
		if (!arg) throw new Error('ARG is not there')
		console.log(`name is ${arg.name}`)
		const original = arg.name
		arg.name = `${arg.name}1`
		await countries.update(arg)
		// get it modified, and set its name back
		const modified = await countries.first({}, p => p.iso3 === 'ARG')
		if (!modified) throw new Error('ARG is not there')
		console.log(`name is ${modified.name}`)
		modified.name = original
		await countries.update(modified)
		// delete its states and it
		await states.deleteAll({}, p => p.countryCode === 'ARG')
		await countries.delete(modified)
		console.log(`countries left: ${(await countries.list({})).length}`)
	} catch (error) {
		console.error(error)
	} finally {
		await client.close()
	}
})()
