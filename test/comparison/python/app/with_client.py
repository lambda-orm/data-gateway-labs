"""λORM with its client: the query of λORM, as it is in the case, read into dataclasses."""
import itertools
import os
from dataclasses import dataclass
from datetime import datetime

from lambdaorm_gateway import connect


@dataclass(slots=True)
class LineItem:
    orderKey: int
    partKey: int
    suppKey: int
    lineNumber: int
    quantity: float
    extendedPrice: float
    discount: float
    tax: float
    returnFlag: str
    lineStatus: str
    shipDate: datetime
    commitDate: datetime
    receiptDate: datetime
    shipInstruct: str
    shipMode: str
    remark: str
    order: 'Order | None' = None
    part: 'Part | None' = None
    supplier: 'Supplier | None' = None

    def __post_init__(self):
        self.shipDate = datetime.fromisoformat(self.shipDate)
        self.commitDate = datetime.fromisoformat(self.commitDate)
        self.receiptDate = datetime.fromisoformat(self.receiptDate)
        if self.order:
            self.order = Order(**self.order)
        if self.part:
            self.part = Part(**self.part)
        if self.supplier:
            self.supplier = Supplier(**self.supplier)


@dataclass(slots=True)
class LinePrice:
    orderKey: int
    lineNumber: int
    extendedPrice: float


@dataclass(slots=True)
class Customer:
    custKey: int
    name: str
    address: str
    nationKey: int
    phone: str
    acctBal: float
    mktSegment: str
    remark: str
    nation: 'Nation | None' = None
    orders: list = ()

    def __post_init__(self):
        if self.nation:
            self.nation = Nation(**self.nation)
        self.orders = [Order(**order) for order in self.orders]


@dataclass(slots=True)
class Order:
    orderKey: int
    custKey: int
    orderStatus: str
    totalPrice: float
    orderDate: datetime
    orderPriority: str
    clerk: str
    shipPriority: int
    remark: str
    customer: Customer | None = None
    lineItems: list = ()

    def __post_init__(self):
        self.orderDate = datetime.fromisoformat(self.orderDate)
        if self.customer:
            self.customer = Customer(**self.customer)
        self.lineItems = [LineItem(**line) for line in self.lineItems]


@dataclass(slots=True)
class Region:
    regionKey: int
    name: str
    remark: str


@dataclass(slots=True)
class Nation:
    nationKey: int
    name: str
    regionKey: int
    remark: str
    region: Region | None = None

    def __post_init__(self):
        if self.region:
            self.region = Region(**self.region)


@dataclass(slots=True)
class Part:
    partKey: int
    name: str
    mfgr: str
    brand: str
    type: str
    partSize: int
    container: str
    retailPrice: float
    remark: str


@dataclass(slots=True)
class Supplier:
    suppKey: int
    name: str
    address: str
    nationKey: int
    phone: str
    acctBal: float
    remark: str
    nation: Nation | None = None
    lineItems: list = ()

    def __post_init__(self):
        if self.nation:
            self.nation = Nation(**self.nation)
        self.lineItems = [LineItem(**line) for line in self.lineItems]


# the rows that are not entities
@dataclass(slots=True)
class LineDetail:
    orderKey: int
    lineNumber: int
    orderDate: datetime
    customer: str
    nation: str
    part: str
    supplier: str
    extendedPrice: float

    def __post_init__(self):
        self.orderDate = datetime.fromisoformat(self.orderDate)


@dataclass(slots=True)
class TopOrder:
    orderKey: int
    orderDate: datetime
    shipPriority: int
    revenue: float

    def __post_init__(self):
        self.orderDate = datetime.fromisoformat(self.orderDate)


@dataclass(slots=True)
class NationTotal:
    name: str
    lines: int
    total: float


@dataclass(slots=True)
class CustomerTotal:
    custKey: int
    orders: int
    total: float


@dataclass(slots=True)
class StatusTotal:
    status: str
    orders: int
    total: float


@dataclass(slots=True)
class PartLine:
    lineNumber: int
    part: str
    quantity: float
    extendedPrice: float


@dataclass(slots=True)
class Pricing:
    returnFlag: str
    lineStatus: str
    sumQty: float
    sumBase: float
    sumDisc: float
    sumCharge: float
    avgQty: float
    avgPrice: float
    avgDisc: float
    orders: int


TYPES = {'line': LineItem, 'price': LinePrice, 'chain': LineItem, 'tree': Customer, 'deep': Supplier, 'detail': LineDetail, 'top': TopOrder,
         'pricing': Pricing, 'nation': NationTotal, 'customerTotal': CustomerTotal, 'status': StatusTotal, 'partLine': PartLine}


class Reader:
    def __init__(self):
        self.client = connect(f"{os.environ['DATA_GATEWAY_URL']}?timeout=600000", api_key=os.environ['DATA_GATEWAY_API_KEY'])
        self.requests = itertools.count()

    def read(self, query, key, use):
        next(self.requests)
        kind = TYPES.get(query['shape'], Order)
        data = query.get('data', {}) | ({} if key is None else {'key': key})
        return use(self.client.execute(query['query'], data, factory=lambda row: kind(**row)))

    def stream(self, query):
        next(self.requests)
        with self.client.stream(query['query'], query.get('data')) as stream:
            for batch in stream:
                yield [LineItem(**row) for row in batch]

    def trips(self):
        return int(repr(self.requests)[6:-1])

    def close(self):
        self.client.close()
