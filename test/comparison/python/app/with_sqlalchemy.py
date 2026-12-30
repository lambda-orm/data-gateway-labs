"""SQLAlchemy 2 with its ORM, on psycopg 3. The relations to one are read with a JOIN (joinedload), and the ones to many with
another statement (selectinload), as its documentation recommends."""
import itertools
import os
from datetime import date

from sqlalchemy import ForeignKey, Numeric, create_engine, desc, event, func, select
from sqlalchemy.orm import DeclarativeBase, Mapped, Session, joinedload, mapped_column, relationship, selectinload

BATCH = 10000


class Base(DeclarativeBase):
    type_annotation_map = {float: Numeric(15, 2, asdecimal=False)}


class Region(Base):
    __tablename__ = 'region'
    regionKey: Mapped[int] = mapped_column('r_regionkey', primary_key=True)
    name: Mapped[str] = mapped_column('r_name')
    remark: Mapped[str | None] = mapped_column('r_comment')


class Nation(Base):
    __tablename__ = 'nation'
    nationKey: Mapped[int] = mapped_column('n_nationkey', primary_key=True)
    name: Mapped[str] = mapped_column('n_name')
    regionKey: Mapped[int] = mapped_column('n_regionkey', ForeignKey('region.r_regionkey'))
    remark: Mapped[str | None] = mapped_column('n_comment')
    region: Mapped[Region] = relationship()


class Part(Base):
    __tablename__ = 'part'
    partKey: Mapped[int] = mapped_column('p_partkey', primary_key=True)
    name: Mapped[str] = mapped_column('p_name')
    mfgr: Mapped[str] = mapped_column('p_mfgr')
    brand: Mapped[str] = mapped_column('p_brand')
    type: Mapped[str] = mapped_column('p_type')
    partSize: Mapped[int] = mapped_column('p_size')
    container: Mapped[str] = mapped_column('p_container')
    retailPrice: Mapped[float] = mapped_column('p_retailprice')
    remark: Mapped[str] = mapped_column('p_comment')


class Supplier(Base):
    __tablename__ = 'supplier'
    suppKey: Mapped[int] = mapped_column('s_suppkey', primary_key=True)
    name: Mapped[str] = mapped_column('s_name')
    address: Mapped[str] = mapped_column('s_address')
    nationKey: Mapped[int] = mapped_column('s_nationkey', ForeignKey('nation.n_nationkey'))
    phone: Mapped[str] = mapped_column('s_phone')
    acctBal: Mapped[float] = mapped_column('s_acctbal')
    remark: Mapped[str] = mapped_column('s_comment')
    nation: Mapped[Nation] = relationship()
    lineItems: Mapped[list['LineItem']] = relationship(back_populates='supplier')


class Customer(Base):
    __tablename__ = 'customer'
    custKey: Mapped[int] = mapped_column('c_custkey', primary_key=True)
    name: Mapped[str] = mapped_column('c_name')
    address: Mapped[str] = mapped_column('c_address')
    nationKey: Mapped[int] = mapped_column('c_nationkey', ForeignKey('nation.n_nationkey'))
    phone: Mapped[str] = mapped_column('c_phone')
    acctBal: Mapped[float] = mapped_column('c_acctbal')
    mktSegment: Mapped[str] = mapped_column('c_mktsegment')
    remark: Mapped[str] = mapped_column('c_comment')
    nation: Mapped[Nation] = relationship()
    orders: Mapped[list['Order']] = relationship(back_populates='customer')


class Order(Base):
    __tablename__ = 'orders'
    orderKey: Mapped[int] = mapped_column('o_orderkey', primary_key=True)
    custKey: Mapped[int] = mapped_column('o_custkey', ForeignKey('customer.c_custkey'))
    orderStatus: Mapped[str] = mapped_column('o_orderstatus')
    totalPrice: Mapped[float] = mapped_column('o_totalprice')
    orderDate: Mapped[date] = mapped_column('o_orderdate')
    orderPriority: Mapped[str] = mapped_column('o_orderpriority')
    clerk: Mapped[str] = mapped_column('o_clerk')
    shipPriority: Mapped[int] = mapped_column('o_shippriority')
    remark: Mapped[str] = mapped_column('o_comment')
    customer: Mapped[Customer] = relationship(back_populates='orders')
    lineItems: Mapped[list['LineItem']] = relationship(back_populates='order')


class LineItem(Base):
    __tablename__ = 'lineitem'
    orderKey: Mapped[int] = mapped_column('l_orderkey', ForeignKey('orders.o_orderkey'), primary_key=True)
    partKey: Mapped[int] = mapped_column('l_partkey', ForeignKey('part.p_partkey'))
    suppKey: Mapped[int] = mapped_column('l_suppkey', ForeignKey('supplier.s_suppkey'))
    lineNumber: Mapped[int] = mapped_column('l_linenumber', primary_key=True)
    quantity: Mapped[float] = mapped_column('l_quantity')
    extendedPrice: Mapped[float] = mapped_column('l_extendedprice')
    discount: Mapped[float] = mapped_column('l_discount')
    tax: Mapped[float] = mapped_column('l_tax')
    returnFlag: Mapped[str] = mapped_column('l_returnflag')
    lineStatus: Mapped[str] = mapped_column('l_linestatus')
    shipDate: Mapped[date] = mapped_column('l_shipdate')
    commitDate: Mapped[date] = mapped_column('l_commitdate')
    receiptDate: Mapped[date] = mapped_column('l_receiptdate')
    shipInstruct: Mapped[str] = mapped_column('l_shipinstruct')
    shipMode: Mapped[str] = mapped_column('l_shipmode')
    remark: Mapped[str] = mapped_column('l_comment')
    order: Mapped[Order] = relationship(back_populates='lineItems')
    part: Mapped[Part] = relationship()
    supplier: Mapped[Supplier] = relationship(back_populates='lineItems')


L, O, C, P, S, N, R = LineItem, Order, Customer, Part, Supplier, Nation, Region
NET = L.extendedPrice * (1 - L.discount)


def detail(query):
    data = query['data']
    found = (select(L.orderKey, L.lineNumber, O.orderDate, C.name.label('customer'), N.name.label('nation'), P.name.label('part'),
                    S.name.label('supplier'), L.extendedPrice)
             .join(L.order).join(O.customer).join(C.nation).join(L.part).join(L.supplier))
    if 'last' in data:
        return found.where(L.orderKey <= data['last'])
    return found.where(O.orderDate >= date.fromisoformat(data['from']), O.orderDate < date.fromisoformat(data['until']),
                       C.mktSegment == data['segment'], P.brand == data['brand'])


def pricing(query):
    return (select(L.returnFlag, L.lineStatus, func.sum(L.quantity).label('sumQty'), func.sum(L.extendedPrice).label('sumBase'),
                   func.sum(NET).label('sumDisc'), func.sum(NET * (1 + L.tax)).label('sumCharge'), func.avg(L.quantity).label('avgQty'),
                   func.avg(L.extendedPrice).label('avgPrice'), func.avg(L.discount).label('avgDisc'), func.count().label('orders'))
            .where(L.shipDate <= date.fromisoformat(query['data']['until']))
            .group_by(L.returnFlag, L.lineStatus).order_by(L.returnFlag, L.lineStatus))


def nation(query):
    data = query['data']
    return (select(N.name, func.count().label('lines'), func.sum(NET).label('total'))
            .join(L.order).join(L.supplier).join(S.nation).join(N.region)
            .where(O.orderDate >= date.fromisoformat(data['from']), O.orderDate < date.fromisoformat(data['until']), R.name == data['region'])
            .group_by(N.name).order_by(N.name))


def top(query):
    day, revenue = date.fromisoformat(query['data']['day']), func.sum(NET).label('revenue')
    return (select(L.orderKey, O.orderDate, O.shipPriority, revenue).join(L.order).join(O.customer)
            .where(C.mktSegment == query['data']['segment'], O.orderDate < day, L.shipDate > day)
            .group_by(L.orderKey, O.orderDate, O.shipPriority).order_by(desc(revenue), O.orderDate).limit(query['size']))


def region_of(load):
    return load.joinedload(N.region)


# the entities
ENTITIES = {
    'line': lambda q, key: select(L).order_by(L.orderKey, L.lineNumber).limit(q['size']),
    'order': lambda q, key: select(O).where(O.custKey == key).order_by(O.orderDate.desc(), O.orderKey).limit(q['size']),
    'orderCustomer': lambda q, key: select(O).where(O.orderKey <= q['data']['last']).options(joinedload(O.customer)),
    'orderLines': lambda q, key: select(O).where(O.orderKey <= q['data']['last']).options(
        *([] if q['id'].startswith('include.lazy/') else [selectinload(O.lineItems)])),
    'orderFull': lambda q, key: select(O).where(O.orderKey == key).options(joinedload(O.customer), selectinload(O.lineItems)),
    'chain': lambda q, key: select(L).where(L.orderKey <= q['data']['last']).options(
        region_of(joinedload(L.order).joinedload(O.customer).joinedload(C.nation)), joinedload(L.part),
        region_of(joinedload(L.supplier).joinedload(S.nation))),
    'tree': lambda q, key: select(C).where(C.custKey <= q['data']['last'] if key is None else C.custKey == key).options(
        region_of(joinedload(C.nation)),
        selectinload(C.orders).selectinload(O.lineItems).options(joinedload(L.part), joinedload(L.supplier))),
    'deep': lambda q, key: select(S).where(S.suppKey <= q['data']['last']).options(
        selectinload(S.lineItems).options(joinedload(L.part), region_of(joinedload(L.order).joinedload(O.customer).joinedload(C.nation)))),
}
# the rows that are not entities
ROWS = {
    'price': lambda q, key: select(L.orderKey, L.lineNumber, L.extendedPrice).order_by(L.orderKey, L.lineNumber).limit(q['size']),
    'detail': lambda q, key: detail(q), 'pricing': lambda q, key: pricing(q), 'nation': lambda q, key: nation(q), 'top': lambda q, key: top(q),
    'customerTotal': lambda q, key: select(O.custKey, func.count().label('orders'), func.sum(O.totalPrice).label('total'))
        .group_by(O.custKey).having(func.count() >= q['data']['least']),
    'status': lambda q, key: select(O.orderStatus, func.count().label('orders'), func.sum(O.totalPrice).label('total'))
        .where(O.custKey == key).group_by(O.orderStatus),
    'partLine': lambda q, key: select(L.lineNumber, P.name.label('part'), L.quantity, L.extendedPrice).join(L.part).where(L.orderKey == key),
}


class Reader:
    def __init__(self):
        self.engine = create_engine(os.environ['DATABASE_URL'], pool_size=10, max_overflow=0, pool_timeout=600)
        self.statements = itertools.count()
        event.listen(self.engine, 'before_cursor_execute', lambda *_: next(self.statements))

    def read(self, query, key, use):
        shape = query['shape']
        with Session(self.engine) as session:
            if shape == 'find':
                return use([session.get(O, key)])
            if shape in ROWS:
                return use(session.execute(ROWS[shape](query, key)).all())
            # the relations that are not loaded are read when they are used, inside the session
            return use(session.scalars(ENTITIES[shape](query, key)).all())

    def stream(self, query):
        with Session(self.engine) as session:
            yield from session.scalars(ENTITIES['line'](query, None), execution_options={'yield_per': BATCH}).partitions()

    def trips(self):
        return int(repr(self.statements)[6:-1])

    def close(self):
        self.engine.dispose()
