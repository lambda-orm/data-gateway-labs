"""Puts the last runs of several tests side by side, from their report.json:
  compare.py summary       the state of each case in each engine and in each client
  compare.py performance   the times and the memory of each language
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


print('\n'.join({'summary': summary, 'performance': performance}[sys.argv[1]]()))
