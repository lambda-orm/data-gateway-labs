"""The step prepare: the data of TPC-H (only the first time), the push, the load through the gateway and its check.
It leaves prepare.json, and cases.json with the cases as every client runs them (their data already generated)."""
import fcntl
import glob
import json
import os
import subprocess

import duckdb

from lib import DATABASE, SF, connect, dgw, entities, fail, lab, log, settle, to_json, write_json

lab = lab()
state = {'tables': []}


def save():
    write_json('prepare.json', state)


def abort(message):
    if len(message) > 3000:     # an error of the gateway brings all the data of its batch
        message = f'{message[:3000]}… ({len(message)} characters)'
    state['error'] = message
    save()
    fail(message)


def generate():
    os.makedirs(os.path.dirname(DATABASE), exist_ok=True)
    # two tests can start at the same time: only one generates, the other waits
    with open(f'{os.path.dirname(DATABASE)}/lock', 'w') as lock:
        fcntl.flock(lock, fcntl.LOCK_EX)
        if os.path.exists(DATABASE):
            return
        log(f'generating TPC-H, scale factor {SF}')
        partial = f'{DATABASE}.partial'
        if os.path.exists(partial):
            os.remove(partial)
        db = duckdb.connect(partial, config={'extension_directory': '/opt/duckdb'})
        db.execute('load tpch')
        db.execute(f'call dbgen(sf={float(SF)})')
        db.close()
        os.rename(partial, DATABASE)


def expand(value, n=None):
    """{"$repeat": 3, "from": 10, "row": {"id": "$n"}} is a list of 3 rows, with $n from 10"""
    if isinstance(value, dict):
        if '$repeat' in value:
            return [expand(value['row'], value['from'] + i) for i in range(value['$repeat'])]
        return {k: expand(v, n) for k, v in value.items()}
    if isinstance(value, list):
        return [expand(v, n) for v in value]
    if isinstance(value, str) and n is not None:
        return n if value == '$n' else value.replace('$n', str(n))
    return value


def dgw_version():
    return subprocess.run(['dgw', '--version'], capture_output=True, text=True).stdout.split()[-1]


def cases():
    only = os.environ.get('ONLY', '')
    found = []
    for path in sorted(glob.glob('/cases/*.json')):
        with open(path) as file:
            found += json.load(file)
    ids = [case['id'] for case in found]
    if repeated := {i for i in ids if ids.count(i) > 1}:
        abort(f'cases with the same id: {sorted(repeated)}')
    known = set(ids) | {case['category'] for case in found}
    if unknown := set(lab.get('unsupported') or {}) - known:
        abort(f'lab.yaml: unsupported names no case nor category: {sorted(unknown)}')
    chosen = [expand(case) for case in found if only in case['id'] or only in case['category']]
    if not chosen:
        abort(f'no case has "{only}" in its id or its category')
    write_json('cases.json', chosen)
    log(f'{len(chosen)} cases')


def load(db, entity, table, columns):
    batch = lab.get('batch', 10000)
    select = ', '.join(f'{column} as "{name}"' for name, column in columns.items())
    key = ', '.join(list(columns.values())[:4])
    cursor = db.execute(f'select {select} from {table} order by {key}')
    names = [d[0] for d in cursor.description]
    rows, elapsed = 0, 0
    while chunk := cursor.fetchmany(batch):
        data = json.dumps([dict(zip(names, row)) for row in chunk], default=to_json, ensure_ascii=False)
        _, error, ms = dgw('execute', f'{entity}.bulkInsert()', '-d', '-', '--compact', stdin=data)
        if error:
            abort(f'load of {entity}, rows {rows + 1} to {rows + len(chunk)}: {error}')
        rows += len(chunk)
        elapsed += ms
    settle(lab)
    out, error, _ = dgw('execute', f'{entity}.map(p => ({{ n: count(1) }}))', '--compact')
    if error:
        abort(f'count of {entity}: {error}')
    counted = json.loads(out)[0]['n']
    state['tables'].append({'entity': entity, 'rows': rows, 'counted': counted, 'ms': round(elapsed)})
    save()
    log(f'{entity}: {rows} rows in {elapsed / 1000:.1f} s')
    if counted != rows:
        abort(f'{entity}: {rows} rows were loaded, but the database has {counted}')


if float(SF) > lab.get('maxSf', 1):
    abort(f"the scale factor of {lab['name']} can be {lab['maxSf']} at most")
save()
cases()
generate()
out, error, _ = dgw('version', '--compact')
if error:
    abort(f'the gateway does not answer: {error}')
state['versions'] = {'gateway': json.loads(out).get('gateway'), 'dgw': dgw_version()}
if lab.get('push', True):
    log('push')
    out, error, ms = dgw('push', '--yes')
    if error:
        abort(f'push: {error}')
    state['pushMs'] = round(ms)
    save()
with connect() as db:
    for entity in entities():
        load(db, *entity)
log('prepared')
