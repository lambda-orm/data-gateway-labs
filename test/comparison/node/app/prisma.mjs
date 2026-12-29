// Prisma, on its adapter of pg. Its client groups only by columns of one table: the totals of an expression, or with a
// JOIN, are written in SQL ($queryRaw), as its documentation says
import { PrismaPg } from '@prisma/adapter-pg'
import prismaClient from '@prisma/client'
import { lazy, trips } from './postgres.mjs'

const BATCH = 10000
const TREE = { nation: { include: { region: true } }, orders: { include: { lineItems: { include: { part: true, supplier: true } } } } }

export async function open () {
	const db = new prismaClient.PrismaClient({ adapter: new PrismaPg({ connectionString: process.env.DATABASE_URL, max: 10 }) })
	const byLine = [{ orderKey: 'asc' }, { lineNumber: 'asc' }]

	const detail = async where => (await db.lineItem.findMany({
		where,
		select: { orderKey: true, lineNumber: true, extendedPrice: true, part: { select: { name: true } }, supplier: { select: { name: true } },
			order: { select: { orderDate: true, customer: { select: { name: true, nation: { select: { name: true } } } } } } }
	})).map(l => ({ orderKey: l.orderKey, lineNumber: l.lineNumber, orderDate: l.order.orderDate, customer: l.order.customer.name,
		nation: l.order.customer.nation.name, part: l.part.name, supplier: l.supplier.name, extendedPrice: l.extendedPrice }))

	const SHAPES = {
		find: async (q, orderKey) => [await db.order.findUnique({ where: { orderKey } })],
		line: q => db.lineItem.findMany({ orderBy: byLine, take: q.size }),
		price: q => db.lineItem.findMany({ select: { orderKey: true, lineNumber: true, extendedPrice: true }, orderBy: byLine, take: q.size }),
		order: (q, custKey) => db.order.findMany({ where: { custKey }, orderBy: [{ orderDate: 'desc' }, { orderKey: 'asc' }], take: q.size }),
		orderCustomer: q => db.order.findMany({ where: { orderKey: { lte: q.data.last } }, include: { customer: true } }),
		async orderLines (q) {
			const where = { orderKey: { lte: q.data.last } }
			if (!lazy(q)) return db.order.findMany({ where, include: { lineItems: true } })
			// it has no lazy relations: the program asks for the lines of each order
			const orders = await db.order.findMany({ where })
			for (const order of orders) order.lineItems = await db.lineItem.findMany({ where: { orderKey: order.orderKey } })
			return orders
		},
		orderFull: async (q, orderKey) => [await db.order.findUnique({ where: { orderKey }, include: { customer: true, lineItems: true } })],
		chain: q => db.lineItem.findMany({
			where: { orderKey: { lte: q.data.last } },
			include: { order: { include: { customer: { include: { nation: { include: { region: true } } } } } }, part: true,
				supplier: { include: { nation: { include: { region: true } } } } }
		}),
		tree: (q, key) => db.customer.findMany({ where: { custKey: key ?? { lte: q.data.last } }, include: TREE }),
		deep: q => db.supplier.findMany({
			where: { suppKey: { lte: q.data.last } },
			include: { lineItems: { include: { part: true, order: { include: { customer: { include: { nation: { include: { region: true } } } } } } } } }
		}),
		detail: q => detail(q.data.last ? { orderKey: { lte: q.data.last } } : {
			order: { orderDate: { gte: new Date(q.data.from), lt: new Date(q.data.until) }, customer: { mktSegment: q.data.segment } },
			part: { brand: q.data.brand }
		}),
		customerTotal: async q => (await db.order.groupBy({
			by: ['custKey'], _count: { orderKey: true }, _sum: { totalPrice: true }, having: { orderKey: { _count: { gte: q.data.least } } }
		})).map(g => ({ custKey: g.custKey, orders: g._count.orderKey, total: g._sum.totalPrice })),
		status: async (q, custKey) => (await db.order.groupBy({
			by: ['orderStatus'], where: { custKey }, _count: { orderKey: true }, _sum: { totalPrice: true }
		})).map(g => ({ status: g.orderStatus, orders: g._count.orderKey, total: g._sum.totalPrice })),
		partLine: async (q, orderKey) => (await db.lineItem.findMany({
			where: { orderKey }, select: { lineNumber: true, quantity: true, extendedPrice: true, part: { select: { name: true } } }
		})).map(l => ({ lineNumber: l.lineNumber, part: l.part.name, quantity: l.quantity, extendedPrice: l.extendedPrice })),
		pricing: q => db.$queryRaw`
			SELECT l_returnflag AS "returnFlag", l_linestatus AS "lineStatus", SUM(l_quantity)::float8 AS "sumQty", SUM(l_extendedprice)::float8 AS "sumBase",
				SUM(l_extendedprice * (1 - l_discount))::float8 AS "sumDisc", SUM(l_extendedprice * (1 - l_discount) * (1 + l_tax))::float8 AS "sumCharge",
				AVG(l_quantity)::float8 AS "avgQty", AVG(l_extendedprice)::float8 AS "avgPrice", AVG(l_discount)::float8 AS "avgDisc", COUNT(*)::int AS orders
			FROM lineitem WHERE l_shipdate <= ${new Date(q.data.until)}::date GROUP BY 1, 2 ORDER BY 1, 2`,
		nation: q => db.$queryRaw`
			SELECT n_name AS name, COUNT(*)::int AS lines, SUM(l_extendedprice * (1 - l_discount))::float8 AS total
			FROM lineitem JOIN orders ON o_orderkey = l_orderkey JOIN supplier ON s_suppkey = l_suppkey JOIN nation ON n_nationkey = s_nationkey
				JOIN region ON r_regionkey = n_regionkey
			WHERE o_orderdate >= ${new Date(q.data.from)}::date AND o_orderdate < ${new Date(q.data.until)}::date AND r_name = ${q.data.region}
			GROUP BY n_name ORDER BY n_name`,
		top: q => db.$queryRaw`
			SELECT l_orderkey AS "orderKey", o_orderdate AS "orderDate", o_shippriority AS "shipPriority", SUM(l_extendedprice * (1 - l_discount))::float8 AS revenue
			FROM lineitem JOIN orders ON o_orderkey = l_orderkey JOIN customer ON c_custkey = o_custkey
			WHERE c_mktsegment = ${q.data.segment} AND o_orderdate < ${new Date(q.data.day)}::date AND l_shipdate > ${new Date(q.data.day)}::date
			GROUP BY l_orderkey, o_orderdate, o_shippriority ORDER BY revenue DESC, o_orderdate LIMIT ${q.size}`
	}

	return {
		read: (query, key) => SHAPES[query.shape](query, key),
		// it has no cursor of the database: a page after the last row of the one before. With the option cursor Prisma sends no LIMIT:
		// each page brings all the rows that are left, and the program has no memory for them. orderKey is also out of the OR for the
		// index: only with the OR, PostgreSQL reads it from its beginning in each page
		async * stream (query) {
			let last
			for (let rest = query.size; rest > 0; rest -= BATCH) {
				const rows = await db.lineItem.findMany({
					orderBy: byLine, take: Math.min(BATCH, rest),
					...(last && { where: { orderKey: { gte: last.orderKey }, OR: [{ orderKey: { gt: last.orderKey } }, { orderKey: last.orderKey, lineNumber: { gt: last.lineNumber } }] } })
				})
				if (rows.length) yield rows
				if (rows.length < BATCH) return
				last = rows.at(-1)
			}
		},
		trips,
		close: () => db.$disconnect()
	}
}
