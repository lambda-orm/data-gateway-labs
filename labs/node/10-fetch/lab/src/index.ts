import { apiKey, createAdmin } from '@lambdaorm/data-gateway-client-node'
import fs from 'fs'

;(async () => {
	// the administration of the gateway (its management port): a session with the API key of the .env
	const admin = createAdmin('http://localhost:9292')
	await admin.login(apiKey(process.env.LAB_API_KEY!))
	try {
		// what λORM reads of the databases of the stage: by table, its columns (with their type), keys and relations
		const structure = await admin.structure('lab')
		fs.writeFileSync('mappings.json', JSON.stringify(structure.mappings, null, 2))
		console.log(`tables read: ${structure.mappings[0].entities.map((e: any) => e.name).join(', ')}`)
		// the differences between the databases and the schema (fetch)
		const fetch = await admin.command('lab', 'fetch')
		for (const mapping of fetch.result as any[]) {
			for (const entity of mapping.entities) console.log(`${entity.name}: ${entity.differences.join(', ')}`)
		}
	} catch (error) {
		console.error(error)
	} finally {
		await admin.logout()
	}
})()
