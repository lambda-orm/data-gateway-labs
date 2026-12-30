// TypeORM: its entities (EntitySchema, that needs no decorators), read with find, or with its query builder the rows that are
// not entities
import 'reflect-metadata'
import { DataSource, EntitySchema, In, LessThanOrEqual } from 'typeorm'
import { lazy, trips } from './postgres.mjs'

const [int, text, date, decimal] = [{ type: 'int' }, { type: 'varchar' }, { type: 'date' }, { type: 'numeric', precision: 15, scale: 2 }]

/** columns: { property: [column, type] }. one: { relation: [entity, property, inverse] }. many: { relation: [entity, inverse] } */
function entity (name, prefix, keys, columns, one = {}, many = {}) {
	const column = property => `${prefix}_${{ remark: 'comment', partSize: 'size' }[property] ?? property.toLowerCase()}`
	return new EntitySchema({
		name, tableName: name === 'Order' ? 'orders' : name.toLowerCase(),
		columns: Object.fromEntries(Object.entries(columns).map(([p, type]) => [p, { ...type, name: column(p), primary: keys.includes(p) }])),
		relations: {
			...Object.fromEntries(Object.entries(one).map(([r, [target, key, inverse]]) =>
				[r, { type: 'many-to-one', target, inverseSide: inverse, joinColumn: { name: column(key) } }])),
			...Object.fromEntries(Object.entries(many).map(([r, [target, inverse]]) => [r, { type: 'one-to-many', target, inverseSide: inverse }]))
		}
	})
}

const LINE = { orderKey: int, partKey: int, suppKey: int, lineNumber: int, quantity: decimal, extendedPrice: decimal, discount: decimal, tax: decimal,
	returnFlag: text, lineStatus: text, shipDate: date, commitDate: date, receiptDate: date, shipInstruct: text, shipMode: text, remark: text }
const entities = [
	entity('Region', 'r', ['regionKey'], { regionKey: int, name: text, remark: text }, {}, { nations: ['Nation', 'region'] }),
	entity('Nation', 'n', ['nationKey'], { nationKey: int, name: text, regionKey: int, remark: text }, { region: ['Region', 'regionKey', 'nations'] },
		{ customers: ['Customer', 'nation'], suppliers: ['Supplier', 'nation'] }),
	entity('Part', 'p', ['partKey'], { partKey: int, name: text, mfgr: text, brand: text, type: text, partSize: int, container: text, retailPrice: decimal,
		remark: text }, {}, { lineItems: ['LineItem', 'part'] }),
	entity('Supplier', 's', ['suppKey'], { suppKey: int, name: text, address: text, nationKey: int, phone: text, acctBal: decimal, remark: text },
		{ nation: ['Nation', 'nationKey', 'suppliers'] }, { lineItems: ['LineItem', 'supplier'] }),
	entity('Customer', 'c', ['custKey'], { custKey: int, name: text, address: text, nationKey: int, phone: text, acctBal: decimal, mktSegment: text,
		remark: text }, { nation: ['Nation', 'nationKey', 'customers'] }, { orders: ['Order', 'customer'] }),
	entity('Order', 'o', ['orderKey'], { orderKey: int, custKey: int, orderStatus: text, totalPrice: decimal, orderDate: date, orderPriority: text,
		clerk: text, shipPriority: int, remark: text }, { customer: ['Customer', 'custKey', 'orders'] }, { lineItems: ['LineItem', 'order'] }),
	entity('LineItem', 'l', ['orderKey', 'lineNumber'], LINE, { order: ['Order', 'orderKey', 'lineItems'], part: ['Part', 'partKey', 'lineItems'],
		supplier: ['Supplier', 'suppKey', 'lineItems'] })
]
const REGION = { nation: { region: true } }
const TREE = { ...REGION, orders: { lineItems: { part: true, supplier: true } } }

export async function open () {
	const db = await new DataSource({ type: 'postgres', url: process.env.DATABASE_URL, entities, poolSize: 10 }).initialize()
	const [lines, orders, customers, suppliers] = ['LineItem', 'Order', 'Customer', 'Supplier'].map(name => db.getRepository(name))
	const byLine = { orderKey: 'ASC', lineNumber: 'ASC' }
	/** A query of rows that are not entities: { alias: expression } */
	const select = (query, columns) => Object.entries(columns).reduce((q, [alias, column]) => q.addSelect(column, alias), query.select([]))

	const SHAPES = {
		find: async (q, orderKey) => [await orders.findOneBy({ orderKey })],
		line: q => lines.find({ order: byLine, take: q.size }),
		price: q => lines.find({ select: { orderKey: true, lineNumber: true, extendedPrice: true }, order: byLine, take: q.size }),
		order: (q, custKey) => orders.find({ where: { custKey }, order: { orderDate: 'DESC', orderKey: 'ASC' }, take: q.size }),
		orderCustomer: q => orders.find({ where: { orderKey: LessThanOrEqual(q.data.last) }, relations: { customer: true } }),
		async orderLines (q) {
			const where = { orderKey: LessThanOrEqual(q.data.last) }
			if (!q.id.startsWith('include.lazy')) return orders.find({ where, relations: { lineItems: true } })
			const found = await orders.find({ where })
			if (lazy(q)) {
				for (const order of found) order.lineItems = await lines.findBy({ orderKey: order.orderKey })
				return found
			}
			// it has no batch of lazy relations: the program asks for the lines of all the orders, and gives them to each one
			const byOrder = Map.groupBy(await lines.findBy({ orderKey: In(found.map(o => o.orderKey)) }), l => l.orderKey)
			for (const order of found) order.lineItems = byOrder.get(order.orderKey) ?? []
			return found
		},
		orderFull: (q, orderKey) => orders.find({ where: { orderKey }, relations: { customer: true, lineItems: true } }),
		chain: q => lines.find({ where: { orderKey: LessThanOrEqual(q.data.last) }, relations: { order: { customer: REGION }, part: true, supplier: REGION } }),
		tree: (q, key) => customers.find({ where: { custKey: key ?? LessThanOrEqual(q.data.last) }, relations: TREE }),
		deep: q => suppliers.find({ where: { suppKey: LessThanOrEqual(q.data.last) }, relations: { lineItems: { part: true, order: { customer: REGION } } } }),
		detail (q) {
			const query = select(lines.createQueryBuilder('l').innerJoin('l.order', 'o').innerJoin('o.customer', 'c').innerJoin('c.nation', 'n')
				.innerJoin('l.part', 'p').innerJoin('l.supplier', 's'), { orderKey: 'l.orderKey', lineNumber: 'l.lineNumber', orderDate: 'o.orderDate',
				customer: 'c.name', nation: 'n.name', part: 'p.name', supplier: 's.name', extendedPrice: 'l.extendedPrice' })
			return (q.data.last ? query.where('l.orderKey <= :last', q.data)
				: query.where('o.orderDate >= :from AND o.orderDate < :until AND c.mktSegment = :segment AND p.brand = :brand', q.data)).getRawMany()
		},
		customerTotal: q => select(orders.createQueryBuilder('o'), { custKey: 'o.custKey', orders: 'COUNT(1)', total: 'SUM(o.totalPrice)' })
			.groupBy('o.custKey').having('COUNT(1) >= :least', q.data).getRawMany(),
		status: (q, key) => select(orders.createQueryBuilder('o'), { status: 'o.orderStatus', orders: 'COUNT(1)', total: 'SUM(o.totalPrice)' })
			.where('o.custKey = :key', { key }).groupBy('o.orderStatus').getRawMany(),
		partLine: (q, key) => select(lines.createQueryBuilder('l').innerJoin('l.part', 'p'),
			{ lineNumber: 'l.lineNumber', part: 'p.name', quantity: 'l.quantity', extendedPrice: 'l.extendedPrice' }).where('l.orderKey = :key', { key }).getRawMany(),
		pricing: q => select(lines.createQueryBuilder('l'), { returnFlag: 'l.returnFlag', lineStatus: 'l.lineStatus', sumQty: 'SUM(l.quantity)',
			sumBase: 'SUM(l.extendedPrice)', sumDisc: 'SUM(l.extendedPrice * (1 - l.discount))', sumCharge: 'SUM(l.extendedPrice * (1 - l.discount) * (1 + l.tax))',
			avgQty: 'AVG(l.quantity)', avgPrice: 'AVG(l.extendedPrice)', avgDisc: 'AVG(l.discount)', orders: 'COUNT(1)' })
			.where('l.shipDate <= :until', q.data).groupBy('l.returnFlag').addGroupBy('l.lineStatus').orderBy('l.returnFlag').addOrderBy('l.lineStatus').getRawMany(),
		nation: q => select(lines.createQueryBuilder('l').innerJoin('l.order', 'o').innerJoin('l.supplier', 's').innerJoin('s.nation', 'n').innerJoin('n.region', 'r'),
			{ name: 'n.name', lines: 'COUNT(1)', total: 'SUM(l.extendedPrice * (1 - l.discount))' })
			.where('o.orderDate >= :from AND o.orderDate < :until AND r.name = :region', q.data).groupBy('n.name').orderBy('n.name').getRawMany(),
		top: q => select(lines.createQueryBuilder('l').innerJoin('l.order', 'o').innerJoin('o.customer', 'c'),
			{ orderKey: 'l.orderKey', orderDate: 'o.orderDate', shipPriority: 'o.shipPriority', revenue: 'SUM(l.extendedPrice * (1 - l.discount))' })
			.where('c.mktSegment = :segment AND o.orderDate < :day AND l.shipDate > :day', q.data).groupBy('l.orderKey').addGroupBy('o.orderDate')
			.addGroupBy('o.shipPriority').orderBy('revenue', 'DESC').addOrderBy('o.orderDate').limit(q.size).getRawMany()
	}

	return {
		read: (query, key) => SHAPES[query.shape](query, key),
		// its stream gives rows, not entities: the names of the columns are the ones of the entity
		async * stream (query) {
			const stream = await select(lines.createQueryBuilder('l'), Object.fromEntries(Object.keys(LINE).map(p => [p, `l.${p}`])))
				.orderBy('l.orderKey').addOrderBy('l.lineNumber').limit(query.size).stream()
			for await (const row of stream) yield [row]
		},
		trips,
		close: () => db.destroy()
	}
}
