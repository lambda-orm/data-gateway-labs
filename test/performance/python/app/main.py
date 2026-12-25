"""Runs one query of raw/cases.json (the variable CASE): each execution makes dataclasses with its rows, and writes its
time, its rows and a checksum. The last line has the memory and the CPU of the whole process."""
import json
import os
import re
import time
from dataclasses import dataclass
from datetime import datetime

from lambdaorm_gateway import GatewayError, connect

RAW = '/results/raw'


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

    def __post_init__(self):
        if self.nation:
            self.nation = Nation(**self.nation)


# the rows with only some columns, or with the totals of a relation: a relation without rows does not come
@dataclass(slots=True)
class Named:
    name: str
    region: 'Named | None' = None

    def __post_init__(self):
        if self.region:
            self.region = Named(**self.region)


@dataclass(slots=True)
class Group:
    lines: int
    total: float
    name: str | None = None


@dataclass(slots=True)
class BriefLine:
    quantity: float
    extendedPrice: float
    part: Named
    supplier: Named

    def __post_init__(self):
        self.part = Named(**self.part)
        self.supplier = Named(**self.supplier)


@dataclass(slots=True)
class BriefOrder:
    orderDate: datetime
    totalPrice: float
    lineItems: list = ()

    def __post_init__(self):
        self.orderDate = datetime.fromisoformat(self.orderDate)
        self.lineItems = [BriefLine(**line) for line in self.lineItems]


@dataclass(slots=True)
class BriefCustomer:
    name: str
    acctBal: float
    nation: Named
    orders: list = ()

    def __post_init__(self):
        self.nation = Named(**self.nation)
        self.orders = [BriefOrder(**order) for order in self.orders]


@dataclass(slots=True)
class YearTotal:
    year: int
    orders: int
    total: float


@dataclass(slots=True)
class CustomerYears:
    custKey: int
    name: str
    orders: list = ()

    def __post_init__(self):
        self.orders = [YearTotal(**order) for order in self.orders]


@dataclass(slots=True)
class OrderModes:
    orderKey: int
    totalPrice: float
    lineItems: list = ()

    def __post_init__(self):
        self.lineItems = [Group(**line) for line in self.lineItems]


@dataclass(slots=True)
class CustomerModes:
    custKey: int
    name: str
    orders: list = ()

    def __post_init__(self):
        self.orders = [OrderModes(**order) for order in self.orders]


@dataclass(slots=True)
class SupplierBrands:
    suppKey: int
    name: str
    nation: Named
    lineItems: list = ()

    def __post_init__(self):
        self.nation = Named(**self.nation)
        self.lineItems = [Group(**line) for line in self.lineItems]


@dataclass(slots=True)
class NationTotals:
    name: str
    customers: list = ()
    suppliers: list = ()

    def __post_init__(self):
        self.customers = [Group(**row) for row in self.customers]
        self.suppliers = [Group(**row) for row in self.suppliers]


@dataclass(slots=True)
class RegionTotals:
    name: str
    nations: list = ()

    def __post_init__(self):
        self.nations = [NationTotals(**nation) for nation in self.nations]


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


def chain(line):
    customer = line.order.customer
    return (line.extendedPrice + line.order.totalPrice + customer.acctBal + customer.nation.region.regionKey
            + line.part.retailPrice + line.supplier.acctBal + line.supplier.nation.region.regionKey)


def tree(customer):
    value = customer.acctBal + (customer.nation.region.regionKey if customer.nation else 0)
    for order in customer.orders:
        value += order.totalPrice
        for line in order.lineItems:
            value += line.extendedPrice
            if line.part:
                value += line.part.retailPrice + line.supplier.acctBal
    return value


def groups(rows):
    return sum(row.lines + row.total for row in rows)


SHAPES = {
    'flat': (LineItem, lambda line: line.extendedPrice),
    'narrow': (LinePrice, lambda line: line.extendedPrice),
    'nested': (Order, lambda order: order.customer.acctBal + sum(line.extendedPrice for line in order.lineItems)),
    'chain': (LineItem, chain),
    'tree': (Customer, tree),
    'brief': (BriefCustomer, lambda customer: customer.acctBal + sum(
        order.totalPrice + sum(line.extendedPrice for line in order.lineItems) for order in customer.orders)),
    'years': (CustomerYears, lambda customer: sum(year.orders + year.total for year in customer.orders)),
    'modes': (CustomerModes, lambda customer: sum(order.totalPrice + groups(order.lineItems) for order in customer.orders)),
    'brands': (SupplierBrands, lambda supplier: groups(supplier.lineItems)),
    'regions': (RegionTotals, lambda region: sum(groups(n.customers) + groups(n.suppliers) for n in region.nations)),
    'aggregate': (Pricing, lambda row: row.sumCharge),
}


def execute(client, case):
    kind, value = SHAPES[case['shape']]
    line = {'ms': 0, 'firstMs': None, 'rows': 0, 'checksum': 0, 'error': None}
    start = time.perf_counter()
    try:
        if case['operation'] == 'stream':
            with client.stream(case['query'], case.get('data')) as stream:
                for batch in stream:
                    rows = [kind(**row) for row in batch]
                    if line['firstMs'] is None:
                        line['firstMs'] = (time.perf_counter() - start) * 1000
                    line['rows'] += len(rows)
                    line['checksum'] += sum(value(row) for row in rows)
        else:
            rows = [kind(**row) for row in client.execute(case['query'], case.get('data'))]
            line['firstMs'] = (time.perf_counter() - start) * 1000
            line['rows'] = len(rows)
            line['checksum'] = sum(value(row) for row in rows)
    except GatewayError as error:
        line['error'] = {'code': str(getattr(error.code, 'value', error.code)), 'message': str(error)}
    line['ms'] = (time.perf_counter() - start) * 1000
    return line


def read(path, pattern):
    with open(path) as file:
        return int(re.search(pattern, file.read())[1])


def main():
    with open(f'{RAW}/cases.json') as file:
        case = next(c for c in json.load(file) if c['id'] == os.environ['CASE'])
    url, key = os.environ['DATA_GATEWAY_URL'], os.environ['DATA_GATEWAY_API_KEY']
    with connect(f'{url}?timeout=600000', api_key=key) as client, open(f'{RAW}/results.jsonl', 'a') as results:
        def write(line):
            results.write(json.dumps({'id': case['id'], **line}) + '\n')

        start = time.perf_counter()
        line = execute(client, case)    # the warm-up
        for run in range(1, case['repeat'] + 1):
            if not line['error']:
                line = execute(client, case)
            write({'run': run, **line})
            if line['error']:
                break
        write({'end': True, 'workMs': (time.perf_counter() - start) * 1000,
               'peakKb': read('/proc/self/status', r'VmHWM:\s+(\d+)'),
               'cpuMs': read('/sys/fs/cgroup/cpu.stat', r'usage_usec (\d+)') / 1000})


main()
