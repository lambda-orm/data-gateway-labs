"""Runs one case of raw/cases.json (the variable CASE) with its variant: client or sqlalchemy.
The same steps as the programs of the other languages: a warm-up, the executions, and a line of JSON for each one."""
import importlib
import json
import math
import os
import re
import threading
import time

RAW = '/results/raw'
# the connections, the caches and the plans need executions before the times are the ones of a program that is already running
WARM_RUNS, WARM_SECONDS, WARM_MOST_SECONDS = 5, 5, 20
QUICK = os.environ.get('QUICK') == '1'


def price(line):
    return line.extendedPrice


def lines(order):
    return sum(line.extendedPrice for line in order.lineItems)


def chain(line):
    customer = line.order.customer
    return (line.extendedPrice + line.order.totalPrice + customer.acctBal + customer.nation.region.regionKey
            + line.part.retailPrice + line.supplier.acctBal + line.supplier.nation.region.regionKey)


def tree(customer):
    value = customer.acctBal + customer.nation.region.regionKey
    for order in customer.orders:
        value += order.totalPrice
        for line in order.lineItems:
            value += line.extendedPrice + line.part.retailPrice + line.supplier.acctBal
    return value


def deep(supplier):
    value = supplier.acctBal
    for line in supplier.lineItems:
        customer = line.order.customer
        value += (line.extendedPrice + line.part.retailPrice + line.order.totalPrice + customer.acctBal
                  + customer.nation.region.regionKey)
    return value


# what says that the rows are the right ones: a value of each level
VALUES = {
    'find': lambda o: o.totalPrice, 'order': lambda o: o.totalPrice, 'line': price, 'stream': price, 'price': price,
    'detail': price, 'partLine': price, 'orderCustomer': lambda o: o.totalPrice + o.customer.acctBal,
    'orderLines': lambda o: o.totalPrice + lines(o), 'orderFull': lambda o: o.totalPrice + o.customer.acctBal + lines(o),
    'chain': chain, 'tree': tree, 'deep': deep, 'top': lambda t: t.revenue, 'pricing': lambda p: p.sumCharge,
    'nation': lambda n: n.total + n.lines, 'customerTotal': lambda c: c.total + c.orders, 'status': lambda s: s.total + s.orders,
}


def number(path, pattern):
    with open(path) as file:
        return int(re.search(pattern, file.read())[1])


def cpu():
    """The CPU that the container has used, in milliseconds"""
    return number('/sys/fs/cgroup/cpu.stat', r'usage_usec (\d+)') / 1000


def now():
    return time.perf_counter() * 1000


def order_key(n):
    """The nth key of the orders of TPC-H, that uses 8 of each 32: 1 to 7, 32 to 39, 64 to 71…"""
    return n // 8 * 32 + n % 8


def at(ordered, p):
    return ordered[max(0, math.ceil(len(ordered) * p) - 1)] if ordered else 0


def read(reader, query, key):
    """(rows, checksum) of a query"""
    value = VALUES[query['shape']]
    if query['shape'] == 'stream':
        count, checksum = 0, 0
        for batch in reader.stream(query):
            count += len(batch)
            checksum += sum(map(value, batch))
        return count, checksum
    return reader.read(query, key, lambda rows: (len(rows), sum(map(value, rows))))


def execute(reader, case):
    if 'keys' not in case:
        return read(reader, case, None)
    found = [read(reader, case, order_key(i)) for i in range(1, case['keys'] + 1)]
    return sum(rows for rows, _ in found), sum(checksum for _, checksum in found)


def timed(reader, case, write, end):
    start, executions = now(), 0
    while executions < 1 or (not QUICK and now() - start < WARM_MOST_SECONDS * 1000
                             and (executions < WARM_RUNS or now() - start < WARM_SECONDS * 1000)):
        execute(reader, case)
        executions += 1
    used, trips, repeat = cpu(), reader.trips(), 1 if QUICK else case['repeat']
    for run in range(1, repeat + 1):
        begin = now()
        rows, checksum = execute(reader, case)
        ms = now() - begin
        write({'run': run, 'error': None, 'ms': ms, 'firstMs': ms, 'rows': rows, 'checksum': checksum})
    end(start, executions + repeat, (cpu() - used) / repeat, (reader.trips() - trips) / repeat)


def in_threads(count, work):
    threads = [threading.Thread(target=work, args=(t,)) for t in range(count)]
    for thread in threads:
        thread.start()
    for thread in threads:
        thread.join()


def load(reader, case, seconds, calls, expected):
    total = {'times': [], 'wrong': 0, 'failed': 0, 'error': None}
    lock, start = threading.Lock(), now()

    def work(t):
        times, wrong, failed, problem = [], 0, 0, None
        i = t * len(calls) // case['threads']    # each thread begins at another call
        while now() - start < seconds * 1000:
            n = i * 7 % len(calls)      # 7 and the calls have no common divisor
            begin = now()
            try:
                if not math.isclose(read(reader, *calls[n])[1], expected[n][1], rel_tol=1e-6, abs_tol=1e-6):
                    wrong += 1
            except Exception as error:  # noqa: BLE001: any failure of a call counts
                failed, problem = failed + 1, {'code': type(error).__name__, 'message': str(error)}
            times.append(now() - begin)
            i += 1
        with lock:
            total['times'] += times
            total['wrong'] += wrong
            total['failed'] += failed
            total['error'] = problem or total['error']

    in_threads(case['threads'], work)
    return total | {'ms': now() - start}


def concurrent(reader, case, write, end):
    start = now()
    calls = [(query, order_key(i) if query['key'] == 'order' else 3 * (i - 1) + 1)
             for i in range(1, case['keys'] + 1) for query in case['operations']]
    # each call once: their total is compared with the one of DuckDB, and each later call with its own
    expected = [None] * len(calls)

    def first(t):
        for n in range(t, len(calls), case['threads']):
            expected[n] = read(reader, *calls[n])

    in_threads(case['threads'], first)
    warm = len(load(reader, case, 1 if QUICK else case['warmSeconds'], calls, expected)['times'])
    used, trips = cpu(), reader.trips()
    found = load(reader, case, 1 if QUICK else case['seconds'], calls, expected)
    spent, times = cpu() - used, sorted(found['times'])
    write({'run': 1, 'error': found['error'], 'ms': at(times, 0.5), 'firstMs': at(times, 0.5), 'rows': sum(e[0] for e in expected),
           'checksum': sum(e[1] for e in expected), 'calls': len(times), 'callsPerSecond': len(times) / found['ms'] * 1000,
           'wrong': found['wrong'], 'failed': found['failed'], 'p50': at(times, 0.5), 'p95': at(times, 0.95), 'p99': at(times, 0.99),
           'programCores': spent / found['ms']})
    end(start, len(calls) + warm + len(times), spent / len(times), (reader.trips() - trips) / len(times))


def main():
    with open(f'{RAW}/cases.json') as file:
        case = next(c for c in json.load(file) if c['id'] == os.environ['CASE'])

    def write(line):
        with open(f'{RAW}/results.jsonl', 'a') as results:
            results.write(json.dumps({'id': case['id'], **line}) + '\n')

    def end(start, executions, cpu_each, trips):
        write({'end': True, 'workMs': now() - start, 'executions': executions, 'cpuEachMs': cpu_each, 'trips': trips,
               'peakKb': number('/proc/self/status', r'VmHWM:\s+(\d+)'), 'cpuMs': cpu()})

    try:
        reader = importlib.import_module(f"with_{case['variant']}").Reader()
        (concurrent if 'threads' in case else timed)(reader, case, write, end)
        reader.close()
    except Exception as error:  # noqa: BLE001: the report says what failed
        write({'run': 1, 'ms': 0, 'error': {'code': type(error).__name__, 'message': str(error)}})


main()
