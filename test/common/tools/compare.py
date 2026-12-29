"""Puts the last runs of several tests side by side, from their report.json:
  compare.py summary       the state of each case in each engine and in each client
  compare.py performance   the times and the memory of each language
  compare.py comparison    λORM and the ORMs of each language, with the same queries
They run in the image of the tools, with the folder test/ in /tests."""
import glob
import json
import sys

from lib import table

MARKS = {'ok': 'ok', 'wrong': '**wrong**', 'error': '**error**', 'unsupported': '–', 'not run': '?'}


def last(family):
    """{test: its last report}: of the runs that were stopped or did not start there is nothing to compare"""
    found = {}
    for path in sorted(glob.glob(f'/tests/{family}/*/results/*/report.json')):
        with open(path) as file:
            report = json.load(file)
        if report['status'] in ('PASSED', 'FAILED'):
            found[path.split('/')[3]] = report
    return found


def runs(reports):
    return table(['Test', 'Result', 'Gateway', 'Scale factor', 'Date', 'Cases'], [
        (name, r['status'], r['environment']['Gateway'], r['environment']['Scale factor'], r['environment']['Date'][:16],
         ', '.join(f'{n} {state}' for state, n in r['count'].items() if n)) for name, r in reports.items()])


def differences(reports, names):
    """What is not the same in all the runs, and makes them not comparable"""
    return [f'{name}: ' + ', '.join(f"{test} {r['environment'].get(name)}" for test, r in reports.items())
            for name in names if len({r['environment'].get(name) for r in reports.values()}) > 1]


def warning(found):
    return ['', '**These runs are not the same, and their results are not comparable:**', '', *(f'- {d}' for d in found)] if found else []


def matrix(reports):
    ids = dict.fromkeys(c['id'] for r in reports.values() for c in r['cases'])
    states = {name: {c['id']: c['state'] for c in r['cases']} for name, r in reports.items()}
    return table(['Case', *reports], [(i, *(MARKS.get(states[name].get(i), '') for name in reports)) for i in ids])


def summary():
    lines = ['# The tests of the data gateway', '', 'The last run of each test. `–` is unsupported, and `?` did not run.']
    for family, title in (('dialects', 'Engines'), ('clients', 'Clients')):
        if reports := last(family):
            lines += ['', f'## {title}', '', runs(reports), *warning(differences(reports, ['Gateway'])), '', matrix(reports)]
    for family, title in (('performance', 'Performance'), ('concurrency', 'Concurrency')):
        if reports := last(family):
            lines += ['', f'## {title}', '', runs(reports)]
    return lines


def performance():
    reports = last('performance')
    if not reports:
        raise SystemExit('no test of performance has run')
    cases = {name: {c['id']: c for c in r['cases']} for name, r in reports.items()}
    ids = list(dict.fromkeys(i for c in cases.values() for i in c))
    lines = ['# The performance of each language', '', runs(reports),
             *warning(differences(reports, ['Gateway', 'Machine', 'Scale factor', 'Database']))]
    for title, field in (('Median time (ms)', 'median'), ('Time to the first rows (ms)', 'firstMs'), ('Rows per second', 'rowsPerSecond'),
                         ('Highest memory of the program (MB)', 'peakMb'), ('CPU of the program (cores on average)', 'cores'),
                         ('CPU of the gateway (cores on average)', 'gatewayCores')):
        rows = [(i, *(cases[name].get(i, {}).get(field) if cases[name].get(i, {}).get('state') == 'ok'
                      else MARKS.get(cases[name].get(i, {}).get('state'), '') for name in reports)) for i in ids]
        lines += ['', f'## {title}', '', table(['Query', *reports], rows, list(reports))]
    return lines


def whole_runs():
    """{lab: its last run of all the queries}: with --only there are fewer cases, and with --latency the times are others"""
    found = {}
    for path in sorted(glob.glob('/tests/comparison/*/results/*/report.json')):
        name = path.split('/')[3]
        with open(path) as file:
            report = json.load(file)
        if name.endswith('-writes') or report['status'] not in ('PASSED', 'FAILED') or report['environment'].get('Network'):
            continue
        # a run with little data only checks the results
        if name not in found or (float(report['environment']['Scale factor']), len(report['cases'])) >= (
                float(found[name]['environment']['Scale factor']), len(found[name]['cases'])):
            found[name] = report
    return found


def comparison():
    reports = whole_runs()
    if not reports:
        raise SystemExit('no test of comparison has run')
    # {(lab, variant): {query: case}}, the variants of λORM first
    cases = {}
    for name, report in reports.items():
        for case in report['cases']:
            cases.setdefault((name, case['variant']), {})[case['name']] = case
    ours = [k for k in cases if k[1] in ('client', 'jpa')]
    orms = [k for k in cases if k not in ours]
    ids = list(dict.fromkeys(i for found in cases.values() for i in found))
    timed, concurrent = [i for i in ids if not i.startswith('concurrent')], [i for i in ids if i.startswith('concurrent')]

    def title(key):
        return key[0] if key[1] == 'client' else f'{key[0]} {key[1]}' if key in ours else key[1]

    def value(key, query, field):
        case = cases[key].get(query, {})
        return case.get(field) if case.get('state') == 'ok' else MARKS.get(case.get('state'), '')

    def rows(keys, queries, field):
        header = ['Query', *map(title, keys)]
        return table(header, [(q, *(value(k, q, field) for k in keys)) for q in queries], header[1:])

    def ratio(ours_key, orm, query, field):
        one, other = value(ours_key, query, field), value(orm, query, field)
        return f'{one / other:.2f}×' if isinstance(one, (int, float)) and isinstance(other, (int, float)) and other else None

    pairs = [(k, o) for k in ours for o in orms if k[0] == o[0]]
    header = ['Query', *(f'{title(k)} / {o[1]}' for k, o in pairs)]
    lines = ['# λORM and the ORMs of each language', '', 'The last complete run of each lab. The queries, the data, the database, the gateway and '
             'the resources of the program are the same.', '', runs(reports),
             *warning(differences(reports, ['Gateway', 'Machine', 'Scale factor', 'Database']))]
    for name, field in (('Time', 'median'), ('CPU of one execution: program, gateway and database', 'cpu'), ('Highest memory of the program (MB)', 'peakMb')):
        unit = ', the median in milliseconds' if field == 'median' else ' (ms)' if field == 'cpu' else ''
        lines += ['', f'## {name}{unit}', '', 'λORM, with the client of each language:', '', rows(ours, timed, field), '', 'The ORMs:', '',
                  rows(orms, timed, field)]
        if field == 'median':
            lines += ['', '## λORM against the ORM of its language', '', 'How many times the time of the ORM: below 1 λORM is faster.', '',
                      table(header, [(q, *(ratio(k, o, q, field) for k, o in pairs)) for q in timed], header[1:])]
    for name, field in (('Calls per second', 'callsPerSecond'), ('p95 (ms)', 'p95')):
        lines += ['', f'## Concurrency: {name}', '', rows([*ours, *orms], concurrent, field)]
    return lines


print('\n'.join({'summary': summary, 'performance': performance, 'comparison': comparison}[sys.argv[1]]()))
