"""The report of the family concurrency: the steps of load, the replicas and what was the limit.
As a program, `concurrency.py <step>` says with its exit code whether a step answered well: start stops the ramp there."""
import collections
import csv
import functools
import json
import math
import sys

from lib import RAW, dgw, lab, read_json, table

# the CPUs of compose.yaml
CPUS = {'gateway': 1, 'database': 12, 'run': 6, 'balancer': 2}
BUSY = 0.85     # from this share of its CPU, a container is at its limit
NOTICE = 3      # seconds the balancer has to notice that a replica died: it asks each second, twice


def rows(name, fields=None):
    try:
        with open(f'{RAW}/{name}') as file:
            return list(csv.DictReader(file, fields))
    except FileNotFoundError:
        return []


@functools.cache
def spans():
    """{step: (begin, end)}, in seconds"""
    found = {}
    for row in rows('steps.csv', ['time', 'what', 'step']):
        found.setdefault(row['step'], {})[row['what']] = int(row['time']) / 1000
    return {step: (s['begin'], s['end']) for step, s in found.items() if len(s) == 2}


@functools.cache
def calls():
    """[(second, {replica: calls answered since its start})], from the CSV of HAProxy"""
    found, header = [], []
    try:
        with open(f'{RAW}/balancer.txt') as file:
            for line in file:
                if line.startswith('time '):
                    found.append((int(line[5:]), {}))
                elif line.startswith('# '):
                    header = line[2:].strip().split(',')
                elif found and header:
                    row = dict(zip(header, line.strip().split(',')))
                    if row.get('status', '').startswith(('UP', 'DOWN', 'DRAIN')):
                        found[-1][1][row['svname']] = int(row['stot'] or 0)
    except FileNotFoundError:
        pass
    return found


def shared(begin, end):
    """The calls each replica got between two moments"""
    inside = [counts for second, counts in calls() if begin - 1 <= second <= end + 1]
    if not inside:
        return {}
    # a replica that is not there any more is in the first samples, and one that just arrived in the last ones
    first, last = {}, {}
    for counts in inside:
        for name, count in counts.items():
            first.setdefault(name, 0 if counts is not inside[0] else count)
            last[name] = count
    return {name: last[name] - first[name] for name in sorted(last)}


def used(name, seconds):
    """{service: [(cores on average, MB) of each container]} of a step"""
    begin, found = {}, {service: [] for service in CPUS}
    for row in rows(f'{name}.usage', ['when', 'container', 'cpu', 'memory']):
        if row['when'] == 'begin':
            begin[row['container']] = int(row['cpu'])
        else:
            cores = (int(row['cpu']) - begin.get(row['container'], 0)) / 1e6 / seconds
            found[row['container'].rsplit('-', 1)[0]].append((cores, int(row['memory']) / 2**20))
    for row in rows(f'{name}.k6', ['container', 'cpu']):
        found['run'].append((int(row['cpu']) / 1e6 / seconds, None))
    return found


def step(name):
    """A step of load with everything that was measured in it, or None"""
    result = read_json(f'{name}.json')
    if not result:
        return None
    settings = lab()
    result['perSecond'] = result['done'] / result['seconds']
    duration = result['duration']
    result['well'] = bool(duration) and result['failed'] <= settings['maxErrors'] and duration['p95'] <= settings['maxP95']
    if name not in spans():
        return result
    begin, end = spans()[name]
    result['shared'] = shared(begin, end)
    cores = used(name, result['seconds'])
    result['cores'] = {service: round(sum(c for c, _ in v), 1) for service, v in cores.items()}
    result['gatewayMb'] = [round(mb) for _, mb in cores['gateway']]
    connections = [(int(r['open']), int(r['busy'])) for r in rows('connections.csv', ['time', 'open', 'busy'])
                   if r['busy'] and begin <= int(r['time']) <= end]
    result['connections'] = max((o for o, _ in connections), default=None)
    busy = sum(b for _, b in connections) / len(connections) if connections else 0
    result['busy'] = round(busy, 1)
    # what was at its limit: the load generator first, because then the rest says nothing
    names = {'run': 'load generator', 'balancer': 'balancer', 'database': 'database', 'gateway': 'gateway'}
    result['limit'] = next((label for service, label in names.items() if cores[service] and
                            max(c for c, _ in cores[service]) >= BUSY * CPUS[service]), None)
    replicas = len(cores['gateway']) or 1
    if not result['limit'] and busy >= BUSY * replicas * int((read_json('settings.json') or {}).get('pool', math.inf)):
        result['limit'] = 'pool'
    return result


def steps():
    """[(replicas, calls at the same time, step)]"""
    found = []
    for name in spans():
        if name.startswith('step-') and (measured := step(name)):
            found.append((int(name.split('-')[1]), int(name.split('-')[2]), measured))
    return found


# ── what each test has to fulfil ─────────────────────────────────────────────────────────────────────────────────────

def case(name, ok, why, expected=None, received=None):
    state = 'not run' if ok is None else 'ok' if ok else 'wrong'
    problems = [{'step': 'run', 'run': 1, 'state': 'wrong', 'why': why, 'query': None, 'data': None, 'operation': None,
                 'expected': expected, 'received': received}] if state == 'wrong' else []
    return {'id': name, 'category': 'concurrency', 'state': state, 'what': why, 'problems': problems}


def load(settings):
    done = steps()
    if not done:
        return [case('load.minimum', None, '')]
    most = max((vus for _, vus, s in done if s['well']), default=0)
    return [case('load.minimum', most >= settings['minimum'],
                 f"it answers well up to {most} calls at the same time; the minimum is {settings['minimum']}")]


def best(done, replicas):
    return max((s for n, _, s in done if n == replicas), key=lambda s: s['perSecond'], default=None)


def scale(settings):
    done = steps()
    numbers = sorted({n for n, _, _ in done})
    wanted = [int(n) for n in read_json('settings.json')['replicas'].split(',')]
    if numbers != sorted(set(wanted)):
        return [case('scale.shared', None, ''), case('scale.gain', None, '')]
    uneven = []
    for n, vus, s in done:
        counts = [c for c in s.get('shared', {}).values() if c]
        if len(counts) < n or min(counts) < sum(counts) / n / 2:
            uneven.append(f'{n} replicas, {vus} calls: {counts}')
    first, last = best(done, numbers[0]), best(done, numbers[-1])
    gain = last['perSecond'] / max(first['perSecond'], 1)
    limit = last.get('limit')
    ok = gain >= settings['minimumGain'] or limit in ('database', 'load generator')
    return [
        case('scale.shared', not uneven, f"every replica gets its part of the calls{': ' + '; '.join(uneven) if uneven else ''}"),
        case('scale.gain', ok, f"with {numbers[-1]} replicas, {gain:.2f} times the calls per second of {numbers[0]}; the minimum is "
             f"{settings['minimumGain']}, unless the limit is the database or the load generator (it was: {limit or 'none found'})"),
    ]


def phases():
    """The phases of elastic: [(name, begin, end, {code: errors}, {replica: calls}, {second of the phase: errors})]"""
    events = [(row['what'], int(row['time']) / 1000) for row in rows('events.csv', ['time', 'what'])]
    failed = []
    try:
        with open(f'{RAW}/calls.log') as file:
            for text in file:
                if text.startswith('{'):
                    failed.append(json.loads(text))
    except FileNotFoundError:
        pass
    found = []
    for (name, begin), (_, end) in zip(events, events[1:]):
        inside = [e for e in failed if begin <= e['time'] / 1000 < end]
        found.append((name, begin, end, dict(collections.Counter(e['code'] for e in inside)), shared(begin, end),
                      collections.Counter(int(e['time'] / 1000 - begin) for e in inside)))
    return found


def elastic(settings):
    found = {name: rest for name, *rest in phases()}
    if set(found) != {'start', 'add', 'remove', 'kill'}:
        return [case(f'elastic.{name}', None, '') for name in ('add', 'remove', 'kill')]
    setup = read_json('settings.json')
    replicas = int(setup['replicas'].split(',')[1])
    errors = {name: sum(rest[2].values()) for name, rest in found.items()}
    late = sum(count for second, count in found['kill'][4].items() if second >= NOTICE)
    working = sum(bool(count) for count in found['add'][3].values())
    left = [count for count in found['kill'][3].values() if count]
    return [
        case('elastic.add', not errors['add'] and not errors['start'] and working == replicas,
             f"the replicas that arrive get calls ({working} of {replicas}) without errors ({errors['start'] + errors['add']})"),
        case('elastic.remove', not errors['remove'], f"a replica leaves without errors ({errors['remove']}: {found['remove'][2]})"),
        # the callers that fail call again at once, and can get to the same replica until the balancer notices
        case('elastic.kill', not late and bool(left),
             f"when a replica dies, only the calls it gets until the balancer notices ({NOTICE} seconds) fail: {errors['kill']} "
             f"({found['kill'][2]}), and {late} after"),
    ]


def ask(query, data):
    out, error, _ = dgw('execute', query, '--compact', '-d', json.dumps(data))
    if error:
        raise SystemExit(f'{query}: {error}')
    return json.loads(out)


def consistency(settings):
    sent = read_json('consistency.json')
    if not sent:
        return [case(f'consistency.{name}', None, '') for name in ('unique', 'counter', 'transaction')]
    created = ask('Regions.filter(p => p.regionKey >= 910000000).map(p => ({ n: count(1) }))', {})[0]['n']
    value = ask('Parts.filter(p => p.partKey == 1).map(p => [p.partSize])', {})[0]['partSize']
    orders = ask('Orders.filter(p => p.orderKey >= 911000000).map(p => ({ n: count(1) }))', {})[0]['n']
    lines = ask('LineItems.filter(p => p.orderKey >= 911000000).map(p => ({ n: count(1) }))', {})[0]['n']
    calls_, half = sent['vus'], sent['vus'] * sent['transactions'] // 2
    return [
        case('consistency.unique', created == sent['unique_created'] == sent['keys']
             and sent['unique_rejected'] == sent['keys'] * (calls_ - 1),
             f"{calls_} callers insert the same {sent['keys']} keys: {sent['unique_created']} confirmed, {sent['unique_rejected']} "
             f"rejected with unique, {created} rows in the database"),
        case('consistency.counter', value == sent['counter_confirmed'] == calls_ * sent['increments'],
             f"{calls_} callers add 1 to the same row {sent['increments']} times each: {sent['counter_confirmed']} confirmed, the "
             f'row has {value}'),
        case('consistency.transaction', orders == sent['transaction_confirmed'] == half and lines == orders * 3
             and sent['transaction_rejected'] == half,
             f"{calls_ * sent['transactions']} transactions, half of them with an error: {sent['transaction_confirmed']} confirmed, "
             f"{sent['transaction_rejected']} undone; the database has {orders} orders and {lines} lines"),
    ]


def judge_all(settings):
    return {'load': load, 'scale': scale, 'elastic': elastic, 'consistency': consistency}[settings['name']](settings)


# ── the tables ───────────────────────────────────────────────────────────────────────────────────────────────────────

def sections(report):
    setup = read_json('settings.json') or {}
    lines = ['## Load', '', table(['', ''], [
        ('Replicas', setup.get('replicas')), ('Calls at the same time', setup.get('steps')), ('Seconds of each step', setup.get('seconds')),
        ('Mix', setup.get('mix')), ('Pool of each replica', setup.get('pool')),
        ('CPU', 'gateway 1 each replica, database 12, k6 6, HAProxy 2')]), '',
        '## Checks', '', table(['Check', 'State', 'What'], [(c['id'], c['state'], c['what']) for c in report['cases']]), '']
    done = steps()
    report['steps'] = [{'replicas': n, 'calls': vus, **s} for n, vus, s in done]
    if done:
        numbers = ['Replicas', 'Calls', 'Calls/s', 'p50', 'p95', 'p99', 'Errors', 'Gateway cores', 'Database cores', 'Connections', 'Busy']
        lines += ['## Steps', '', 'Milliseconds. `Connections` are the most the database had open, and `Busy` the ones working on '
                  'average. `Limit` is what was at the limit of its CPU, or the pool with all its connections busy.', '',
                  table([*numbers[:7], 'Answers well', *numbers[7:], 'Limit'],
                        [(n, vus, round(s['perSecond']), *(round(s['duration'][p], 1) if s['duration'] else None for p in ('p50', 'p95', 'p99')),
                          f"{s['failed'] * 100:.2f} %", 'yes' if s['well'] else 'no', s.get('cores', {}).get('gateway'),
                          s.get('cores', {}).get('database'), s.get('connections'), s.get('busy'), s.get('limit')) for n, vus, s in done],
                        numbers), '']
        wrong = [(n, vus, code, count) for n, vus, s in done for code, count in s['errors'].items()]
        if wrong:
            lines += ['### Errors', '', table(['Replicas', 'Calls', 'Error', 'How many'], wrong, ['Replicas', 'Calls', 'How many']), '']
        lines += ['### Replicas', '', table(['Replicas', 'Calls', 'Calls of each replica', 'Memory of each replica (MB)'],
                                            [(n, vus, ', '.join(str(c) for c in s.get('shared', {}).values()),
                                              ', '.join(map(str, s.get('gatewayMb', [])))) for n, vus, s in done], ['Replicas', 'Calls']), '']
        n, vus, slowest = done[-1]
        lines += ['### Queries', '', f'Of the last step: {n} replicas, {vus} calls at the same time.', '',
                  table(['Query', 'Calls', 'p50', 'p95', 'p99'],
                        [(name, q['calls'], *(round(q[p], 1) for p in ('p50', 'p95', 'p99'))) for name, q in slowest['queries'].items()],
                        ['Calls', 'p50', 'p95', 'p99']), '']
    if report['test'].endswith('/scale') and done:
        numbers = sorted({n for n, _, _ in done})
        base = best(done, numbers[0])['perSecond'] / numbers[0]
        lines += ['## Efficiency', '', 'The best calls per second of each number of replicas, divided by as many times the ones of '
                  'one replica: 100 % is a perfect scaling.', '',
                  table(['Replicas', 'Calls/s', 'Efficiency'], [(n, round(best(done, n)['perSecond']), f"{best(done, n)['perSecond'] / n / base * 100:.0f} %")
                                                                for n in numbers], ['Replicas', 'Calls/s', 'Efficiency']), '']
    if report['test'].endswith('/elastic') and (found := phases()):
        what = {'start': 'the first replicas', 'add': 'replicas arrive', 'remove': 'one leaves (out of HAProxy, and docker stop)', 'kill': 'one dies (docker kill)'}
        lines += ['## Phases', '', table(['Phase', 'Seconds', 'Calls/s', 'Calls of each replica', 'Errors'],
                                         [(what[name], round(end - begin), round(sum(counts.values()) / (end - begin)),
                                           ', '.join(f'{r}: {c}' for r, c in counts.items()), errors or 0) for name, begin, end, errors, counts, _ in found],
                                         ['Seconds', 'Calls/s']), '']
    return lines


if __name__ == '__main__':
    measured = step(sys.argv[1])
    sys.exit(0 if measured and measured['well'] else 1)
