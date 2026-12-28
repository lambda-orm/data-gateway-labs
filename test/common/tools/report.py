"""The step report: compares every result with the expected one and writes report.md, report.json and errors.log.
It always runs, also when the preparation failed or the test was stopped. Its exit code is the one of the test:
0 passed, 1 failed cases, 3 the preparation failed, 4 stopped."""
import functools
import gzip
import json
import math
import os
import re
import shutil
import statistics
import sys

import duckdb

import comparison
import concurrency
import performance
from lib import DATABASE, RAW, RESULTS, dgw, entities, lab, log, percentile, read_json, table, to_json

EXIT = {'PASSED': 0, 'FAILED': 1, 'SETUP FAILED': 3, 'STOPPED': 4}
# the families whose cases are not only a result: their module judges them and writes their tables
FAMILIES = {'performance': performance, 'comparison': comparison, 'concurrency': concurrency}
STATES = ['ok', 'wrong', 'error', 'unsupported', 'not run']


# ── comparing ────────────────────────────────────────────────────────────────────────────────────────────────────────

def normalize(value):
    """The same form for what is equal: no nulls, and a date without time as its day"""
    if isinstance(value, dict):
        return {k: normalize(v) for k, v in value.items() if v is not None}
    if isinstance(value, list):
        return [normalize(v) for v in value]
    if isinstance(value, str) and (day := re.fullmatch(r'(\d{4}-\d\d-\d\d)[T ]00:00:00(\.0+)?(Z|\+00:00)?', value)):
        return day[1]
    return value


def number(value):
    return isinstance(value, (int, float)) and not isinstance(value, bool)


def sort_key(value):
    """For the lists without an order: first by what is exact, then by the numbers with their tolerance"""
    numbers = []

    def exact(v):
        if isinstance(v, dict):
            return {k: exact(v[k]) for k in sorted(v)}
        if isinstance(v, list):
            return sorted((exact(x) for x in v), key=lambda x: json.dumps(x, sort_keys=True))
        if isinstance(v, float) and not v.is_integer():
            numbers.append(round(v, 4))
            return None
        return int(v) if number(v) else v

    text = json.dumps(exact(value), ensure_ascii=False)
    return text, numbers


def difference(expected, received, ordered, path='result'):
    """The first difference, or None"""
    if number(expected) and number(received):
        same = math.isclose(expected, received, rel_tol=1e-9, abs_tol=1e-6)
    elif isinstance(expected, dict) and isinstance(received, dict):
        if set(expected) != set(received):
            return f'{path}: expected the properties {sorted(expected)}, received {sorted(received)}'
        # the order of a query is only the one of its rows, not the one of their includes
        return next((d for k in expected if (d := difference(expected[k], received[k], False, f'{path}.{k}'))), None)
    elif isinstance(expected, list) and isinstance(received, list):
        if len(expected) != len(received):
            return f'{path}: expected {len(expected)} rows, received {len(received)}'
        if not ordered:
            expected, received = sorted(expected, key=sort_key), sorted(received, key=sort_key)
        first = next((d for i, (e, r) in enumerate(zip(expected, received))
                      if (d := difference(e, r, False, f'{path}[{i}]'))), None)
        if first and not ordered:
            # the position says nothing without an order: the rows that are only on one side do
            keys = [{str(sort_key(row)) for row in rows} for rows in (expected, received)]
            missing = next((row for row in expected if str(sort_key(row)) not in keys[1]), None)
            extra = next((row for row in received if str(sort_key(row)) not in keys[0]), None)
            if missing is not None or extra is not None:
                return f'{path}: expected the row {short(missing)}, received instead {short(extra)}'
        return first
    else:
        same = type(expected) is type(received) and expected == received
    return None if same else f'{path}: expected {short(expected)}, received {short(received)}'


def short(value, length=300):
    return cut(json.dumps(value, ensure_ascii=False, default=to_json), length)


def cut(text, length=4000):
    return text if len(text) <= length else f'{text[:length]}… ({len(text)} characters)'


def is_sorted(query):
    """Whether the query itself, and not one of its includes or subqueries, has a sort"""
    depth, text = 0, re.sub(r'"[^"]*"', '""', query)
    for i, char in enumerate(text):
        depth += (char == '(') - (char == ')')
        if depth == 0 and text.startswith('.sort(', i):
            return True
    return False


class References:
    """The expected results of the reads, that DuckDB calculates on the same data. Its views have the names of the
    model: select orderKey from Orders"""

    def __init__(self):
        self.db = None

    @functools.cache
    def rows(self, sql):
        if not self.db:
            self.db = duckdb.connect()
            self.db.execute(f"attach '{DATABASE}' as tpch (read_only)")
            for entity, table, columns in entities():
                select = ', '.join(f'{column} as "{name}"' for name, column in columns.items())
                self.db.execute(f'create view "{entity}" as select {select} from tpch.{table}')
        cursor = self.db.execute(sql)
        names = [d[0] for d in cursor.description]
        rows = [dict(zip(names, row)) for row in cursor.fetchall()]
        return normalize(json.loads(json.dumps(rows, default=to_json)))


def check(step, line, references):
    """(state, why) of an execution"""
    expect = step.get('expect', {})
    if 'error' in expect:
        if not line['error']:
            return 'wrong', f"expected the error {expect['error']}, but it ended well"
        if line['error']['code'] != expect['error']:
            return 'wrong', f"expected the error {expect['error']}, received {line['error']['code']}: {line['error']['message']}"
        return 'ok', None
    if line['error']:
        return 'error', line['error']['message']
    if 'rows' in expect and expect['rows'] != line['rows']:
        return 'wrong', f"expected {expect['rows']} rows, received {line['rows']}"
    if 'reference' in step:
        expected = references.rows(step['reference'])
    elif 'result' in expect:
        expected = normalize(expect['result'])
    else:
        return 'ok', None
    why = difference(expected, normalize(line['result']), is_sorted(step['query']))
    return ('wrong', why) if why else ('ok', None)


# ── the cases ────────────────────────────────────────────────────────────────────────────────────────────────────────

def judge(case, lines, unsupported, references):
    """The case with its state, its times and its problems"""
    result = {'id': case['id'], 'category': case['category'], 'state': 'not run', 'rows': None, 'median': None,
              'p95': None, 'problems': []}
    steps = {'setup': case.get('setup', []), 'run': [case] * case.get('repeat', 1), 'verify': case.get('verify', []),
             'cleanup': case.get('cleanup', [])}
    states = []
    for line in lines:
        step = steps[line['step']][line['run'] - 1]
        # what a setup and a cleanup return doesn't matter, unless it is an error
        state, why = check(step if line['step'] in ('run', 'verify') else {}, line, references)
        states.append(state)
        if why and not any(p['why'] == why for p in result['problems']):
            result['problems'].append({'step': line['step'], 'run': line['run'], 'state': state, 'why': why,
                                       'query': step['query'], 'data': step.get('data'), 'operation': step['operation'],
                                       'expected': step.get('reference') or step.get('expect'),
                                       'received': line['error'] or line['result'], 'sent': line.get('sent')})
    runs = [line for line in lines if line['step'] == 'run']
    if runs:
        times = [line['ms'] for line in runs]
        result |= {'rows': runs[0]['rows'], 'median': round(statistics.median(times), 1),
                   'p95': round(percentile(times, 0.95), 1)}
    complete = sum(line['step'] != 'cleanup' for line in lines) == sum(len(s) for n, s in steps.items() if n != 'cleanup')
    if 'error' in states:
        result['state'] = 'error'
    elif 'wrong' in states:
        result['state'] = 'wrong'
    elif complete:
        result['state'] = 'ok'
    reason = unsupported.get(case['id']) or unsupported.get(case['category'])
    if reason:
        result['reason'] = reason
        if result['state'] in ('error', 'wrong'):
            result |= {'state': 'unsupported', 'problems': []}
    return result


def read_results():
    lines = {}
    try:
        with open(f'{RAW}/results.jsonl') as file:
            for text in file:
                try:
                    line = json.loads(text)
                except json.JSONDecodeError:
                    continue    # the line that was being written when the test was stopped
                lines.setdefault(line['id'], []).append(line)
    except FileNotFoundError:
        pass
    return lines


# ── the report ───────────────────────────────────────────────────────────────────────────────────────────────────────

def markdown(report):
    env, prepare, count = report['environment'], report['preparation'], report['count']
    lines = [f"# {report['test']}: {report['status']}", '',
             ', '.join(f'{count[s]} {s}' for s in STATES if count[s]) or 'No case ran', '',
             '## Environment', '', table(['', ''], env.items()), '', '## Preparation', '']
    if prepare.get('error'):
        lines += ['It failed:', '', '```text', prepare['error'], '```', '']
    lines += [f"Start of the containers: {report['startMs'] / 1000:.1f} s"
              + (f", push: {prepare['pushMs'] / 1000:.2f} s" if 'pushMs' in prepare else ''), '']
    if prepare.get('tables'):
        lines += [table(['Entity', 'Rows', 'Seconds', 'Rows/s'],
                        [(t['entity'], t['rows'], f"{t['ms'] / 1000:.2f}", round(t['rows'] / max(t['ms'], 1) * 1000))
                         for t in prepare['tables']], ['Rows', 'Seconds', 'Rows/s']), '']
    surprises = [c for c in report['cases'] if c.get('reason') and c['state'] == 'ok']
    if surprises:
        lines += ['## Declared unsupported, but they work', '', 'Update `unsupported` in `lab.yaml`:', '',
                  *(f"- `{c['id']}`: {c['reason']}" for c in surprises), '']
    failed = [c for c in report['cases'] if c['problems']]
    if failed:
        lines += ['## Failures', '', 'Their queries, data and SQL are in `errors.log`.', '',
                  table(['Case', 'State', 'Problem'], [(c['id'], c['state'], c['problems'][0]['why'][:300]) for c in failed]), '']
    if family := FAMILIES.get(report['test'].split('/')[0]):
        lines += family.sections(report)
    elif report['cases']:
        lines += ['## Cases', '', 'Milliseconds.' if report['environment'].get('Client') else
                  'Milliseconds; the time of dgw includes the start of its process.', '',
                  table(['Case', 'Category', 'State', 'Rows', 'Median', 'p95'],
                        [(c['id'], c['category'], c['state'], c['rows'], c['median'], c['p95']) for c in report['cases']],
                        ['Rows', 'Median', 'p95']), '']
    unsupported = [c for c in report['cases'] if c['state'] == 'unsupported']
    if unsupported:
        lines += ['## Unsupported', '', *(f"- `{c['id']}`: {c['reason']}" for c in unsupported), '']
    return '\n'.join(lines)


def quote(text):
    return "'" + text.replace("'", "'\\''") + "'"


def errors(report):
    """The text of errors.log, or an empty one"""
    blocks = []
    if error := report['preparation'].get('error'):
        blocks.append(f'== preparation\n{error}\n')
    for case in report['cases']:
        for problem in case['problems']:
            if not problem['query']:    # a check of concurrency
                blocks.append(f"== {case['id']}: {problem['state']}\nproblem:  {problem['why']}\n")
                continue
            where = '' if problem['step'] == 'run' else f" ({problem['step']} {problem['run']})"
            data = None if problem['data'] is None else json.dumps(problem['data'], ensure_ascii=False)
            plan, error, _ = dgw('plan', problem['query'], '--compact', timeout=20) \
                if problem['operation'] != 'executeScript' else ('', None, 0)
            command = {'execute': 'execute', 'stream': 'stream', 'executeScript': 'script'}[problem['operation']]
            repeat = f"docker compose run --rm prepare dgw {command} {quote(problem['query'])}"
            if data and len(data) <= 4000:
                repeat += f' -d {quote(data)}'
            blocks.append('\n'.join([
                f"== {case['id']}{where}: {problem['state']}",
                f"problem:  {cut(problem['why'])}",
                f"query:    {problem['query']}",
                *([f"sent:     {problem['sent']}"] if problem.get('sent') else []),     # JPA: its JPQL
                f"data:     {short(problem['data'], 4000)}",
                f"expected: {short(problem['expected'], 4000)}",
                f"received: {short(problem['received'], 4000)}",
                f"plan:     {cut((plan or error or 'a script has no plan').strip())}",
                f"repeat:   ./start --keep --only {case['id']}",
                f'          {repeat}' + (' -d …    # the data is in raw/cases.json' if data and len(data) > 4000 else ''),
                '']))
    return '\n'.join(blocks)


def compress():
    """The results of a run are tens of MB of text"""
    if os.path.exists(path := f'{RAW}/results.jsonl'):
        with open(path, 'rb') as source, gzip.open(f'{path}.gz', 'wb', compresslevel=4) as target:
            shutil.copyfileobj(source, target)
        os.remove(path)


def main():
    run = read_json('run.json')
    prepare = read_json('prepare.json', {})
    settings = lab()
    cases = read_json('cases.json', [])
    lines, references = read_results(), References()
    if settings['family'] == 'concurrency':
        judged = concurrency.judge_all(settings) if run['status'] != 'setup failed' else []
    else:
        judges = FAMILIES.get(settings['family'], sys.modules[__name__])
        judged = [judges.judge(case, lines.get(case['id'], []), settings.get('unsupported') or {}, references) for case in cases]
    count = {state: sum(c['state'] == state for c in judged) for state in STATES}
    if run['status'] == 'stopped':
        status = 'STOPPED'
    elif run['status'] == 'setup failed':
        status = 'SETUP FAILED'
        prepare.setdefault('error', 'the containers or the step prepare failed: see run.log, gateway.log and database.log')
    else:
        # a case that did not run is a failure too: the step run ended before its time
        status = 'FAILED' if count['wrong'] or count['error'] or count['not run'] else 'PASSED'
    versions = prepare.get('versions') or {}
    report = {
        'test': f"{settings['family']}/{settings['name']}", 'status': status, 'count': count,
        'environment': {
            'Date': run['started'], 'Gateway': f"{versions.get('gateway', 'unknown')} ({run['gatewayImage']})",
            **({'Client': run['client']} if run['client'] else {}), 'dgw': versions.get('dgw', 'unknown'), 'Database': f"{settings['dialect']} ({run['databaseImage']})",
            'Scale factor': run['sf'], 'Machine': run['machine'], 'Docker': run['docker'],
            **({'Network': run['network']} if run.get('network') else {}),
        },
        'startMs': run['startMs'], 'preparation': prepare, 'cases': judged,
    }
    with open(f'{RESULTS}/report.md', 'w') as file:
        file.write(markdown(report))
    if text := errors(report):
        with open(f'{RESULTS}/errors.log', 'w') as file:
            file.write(text)
    for case in judged:
        case['problems'] = [{'step': p['step'], 'state': p['state'], 'why': p['why']} for p in case['problems']]
    with open(f'{RESULTS}/report.json', 'w') as file:
        json.dump(report, file, indent=1, ensure_ascii=False)
    compress()
    log(f"{status}: " + (', '.join(f'{n} {state}' for state, n in count.items() if n) or 'no case ran'))
    sys.exit(EXIT[status])


main()
