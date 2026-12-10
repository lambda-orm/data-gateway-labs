import { apiKey, connect, createAdmin } from '@lambdaorm/data-gateway-client-node'
import fs from 'fs'

;(async () => {
	const admin = createAdmin('http://localhost:9292')
	await admin.login(apiKey(process.env.LAB_API_KEY!))
	try {
		const data = JSON.parse(fs.readFileSync('countries.json', 'utf-8'))
		// what incorporate would do: the diff of the lambdaORM.yaml, the rows of each entity and the sentences of its push
		const preview = await admin.preview('lab', 'incorporate', { data, name: 'Countries' })
		console.log('rows:', JSON.stringify(preview.rows))
		// incorporate: the entities of the data in the schema, their tables and the data
		const job = await admin.command('lab', 'incorporate', { data, name: 'Countries' })
		console.log('incorporate:', JSON.stringify((job.result as any).results.map((r: any) => r.description)))
		console.log(fs.readFileSync('lambdaORM.yaml', 'utf-8').split('\n').slice(0, 12).join('\n'))
		// the data is there, with its relations
		const client = await connect('http://localhost:9291/lab', { apiKey: process.env.LAB_API_KEY })
		const argentina = await client.execute('Countries.include(p => [p.region, p.timezones]).filter(p => p.name == name)', { name: 'Argentina' })
		console.log(JSON.stringify(argentina, null, 2))
		await client.close()
	} catch (error) {
		console.error(error)
	} finally {
		await admin.logout()
	}
})()
