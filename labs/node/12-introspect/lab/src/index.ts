import { apiKey, connect, createAdmin } from '@lambdaorm/data-gateway-client-node'
import fs from 'fs'

;(async () => {
	const admin = createAdmin('http://localhost:9292')
	await admin.login(apiKey(process.env.LAB_API_KEY!))
	try {
		const data = JSON.parse(fs.readFileSync('countries.json', 'utf-8'))
		// what introspect would do: the diff of the lambdaORM.yaml, the rows of each entity and the sentences of its push
		const preview = await admin.preview('lab', 'introspect', { data, name: 'Countries' })
		console.log('rows:', JSON.stringify(preview.rows))
		// introspect: the entities of the data in the schema, their tables
		const job = await admin.command('lab', 'introspect', { data, name: 'Countries' })
		console.log('introspect:', JSON.stringify((job.result as any).results.map((r: any) => r.description)))
		console.log(fs.readFileSync('lambdaORM.yaml', 'utf-8').split('\n').slice(0, 12).join('\n'))
	} catch (error) {
		console.error(error)
	} finally {
		await admin.logout()
	}
})()
