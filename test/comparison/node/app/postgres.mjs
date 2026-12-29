// What Prisma and TypeORM share: the driver of PostgreSQL (pg), that counts the statements they send
import pg from 'pg'

let statements = 0
const query = pg.Client.prototype.query
pg.Client.prototype.query = function (...args) { statements++; return query.apply(this, args) }
// numeric and bigint as numbers, not as text
pg.types.setTypeParser(1700, parseFloat)
pg.types.setTypeParser(20, Number)

export const trips = () => statements
export const lazy = query => query.id?.startsWith('include.lazy/')
