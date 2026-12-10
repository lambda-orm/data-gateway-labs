import { connect } from '@lambdaorm/data-gateway-client-node'

// A script of λORM: its statements run in the gateway, in one transaction. All of them are written, or none.
const insertAndRename = `
	orm.execute("Countries.insert().include(p => p.states)", country);
	orm.execute("Countries.updateAll(p => ({ name: name })).filter(p => p.iso3 == iso3)", { name: "Argentina!", iso3: country.iso3 });
	orm.execute("Countries.filter(p => p.iso3 == iso3).include(p => p.states)", { iso3: country.iso3 })
`
// a script that fails after it wrote: nothing of it stays
const insertAndFail = `
	orm.execute("Countries.insert()", country);
	throw { status: 422, message: "something went wrong after the insert" }
`

;(async () => {
	const client = await connect('http://localhost:9291/lab', { apiKey: process.env.LAB_API_KEY })
	try {
		const country = { name: 'Argentina', iso3: 'ARG', states: [{ id: 1, name: 'Bs As' }, { id: 2, name: 'Cordoba' }] }
		// the value of a script is the one of its last statement
		const inserted = await client.executeScript(insertAndRename, { country })
		console.log('committed:', JSON.stringify(inserted))
		try {
			await client.executeScript(insertAndFail, { country: { name: 'Brazil', iso3: 'BRA' } })
		} catch (error: any) {
			console.log(`rolled back: ${error.message}`)
		}
		const bra = await client.execute('Countries.filter(p => p.iso3 == "BRA")')
		console.log(`Brazil is there: ${bra.length > 0}`)
		// delete everything, in one script too
		await client.executeScript('orm.execute("States.deleteAll()"); orm.execute("Countries.deleteAll()")')
	} catch (error) {
		console.error(error)
	} finally {
		await client.close()
	}
})()
