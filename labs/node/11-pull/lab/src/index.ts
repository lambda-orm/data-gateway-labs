import { apiKey, createAdmin } from '@lambdaorm/data-gateway-client-node'
import fs from 'fs'

;(async () => {
	const admin = createAdmin('http://localhost:9292')
	await admin.login(apiKey(process.env.LAB_API_KEY!))
	try {
		// what pull would write in the lambdaORM.yaml: its diff
		const preview = await admin.preview('lab', 'pull')
		console.log(`pull will change the lambdaORM.yaml: +${(preview.diff as any).added} -${(preview.diff as any).removed} lines`)
		// pull: the entities of the tables in the schema (the gateway writes the lambdaORM.yaml, a volume of this folder)
		const pulled = await admin.command('lab', 'pull')
		console.log('pulled:', JSON.stringify(pulled.result))
		console.log(fs.readFileSync('lambdaORM.yaml', 'utf-8').split('\n').slice(0, 12).join('\n'))
		// now the databases and the schema are the same
		const fetch = await admin.command('lab', 'fetch')
		const differences = (fetch.result as any[]).flatMap(m => m.entities)
		console.log(`differences after pull: ${differences.length}`)
	} catch (error) {
		console.error(error)
	} finally {
		await admin.logout()
	}
})()
