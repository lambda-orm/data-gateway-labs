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

    def __post_init__(self):
        self.shipDate = datetime.fromisoformat(self.shipDate)
        self.commitDate = datetime.fromisoformat(self.commitDate)
        self.receiptDate = datetime.fromisoformat(self.receiptDate)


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
    customer: Customer
    lineItems: list

    def __post_init__(self):
        self.orderDate = datetime.fromisoformat(self.orderDate)
        self.customer = Customer(**self.customer)
        self.lineItems = [LineItem(**line) for line in self.lineItems]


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


SHAPES = {
    'flat': (LineItem, lambda line: line.extendedPrice),
    'narrow': (LinePrice, lambda line: line.extendedPrice),
    'nested': (Order, lambda order: order.customer.acctBal + sum(line.extendedPrice for line in order.lineItems)),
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
