"""What the steps share: the files of the run, the model, dgw and the data of TPC-H."""
import datetime
import decimal
import json
import math
import os
import subprocess
import sys
import time

import duckdb
import yaml

RESULTS = '/results'
RAW = f'{RESULTS}/raw'
SF = os.environ.get('SF', '0.01')
DATABASE = f'/data/sf{SF}/tpch.duckdb'


def log(message):
    print(f"{datetime.datetime.now():%H:%M:%S} {message}", flush=True)


def lab():
    with open('/lab.yaml') as file:
        return yaml.safe_load(file)


def entities():
    """The entities of TPC-H in the order of their dependencies: [(entity, table, {property: column})]"""
    with open('/model/lambdaORM.yaml') as file:
        model = yaml.safe_load(file)
    # the model declares each entity after the ones it refers to
    return [(e['name'], e['mapping'], {p['name']: p['mapping'] for p in e['properties']})
            for e in model['infrastructure']['mappings'][0]['entities'] if e['name'] != 'Notes']


def settle(settings):
    """Waits until the engine lets read what was written, when it is not at once (settleMs of lab.yaml)"""
    time.sleep(settings.get('settleMs', 0) / 1000)


def write_json(name, value):
    os.makedirs(RAW, exist_ok=True)
    with open(f'{RAW}/{name}', 'w') as file:
        json.dump(value, file, indent=1, ensure_ascii=False)


def read_json(name, default=None):
    try:
        with open(f'{RAW}/{name}') as file:
            return json.load(file)
    except FileNotFoundError:
        return default


def to_json(value):
    """What json.dumps doesn't know: the decimals and the dates of DuckDB"""
    if isinstance(value, decimal.Decimal):
        return float(value)
    if isinstance(value, (datetime.date, datetime.datetime)):
        return value.isoformat()
    raise TypeError(type(value))


def dgw(*args, stdin=None, timeout=600):
    """Runs dgw: (its output, its error or None, milliseconds)"""
    start = time.perf_counter()
    done = subprocess.run(['dgw', *args, '--timeout', f'{timeout}s'], input=stdin, capture_output=True, text=True)
    ms = (time.perf_counter() - start) * 1000
    return done.stdout, None if done.returncode == 0 else (done.stderr.strip() or f'exit code {done.returncode}'), ms


# ── the reports ──────────────────────────────────────────────────────────────────────────────────────────────────────

def percentile(values, p):
    return sorted(values)[max(0, math.ceil(len(values) * p) - 1)]


def cell(text):
    return str(text).replace('|', '\\|').replace('\n', ' ')


def table(header, rows, right=()):
    lines = [f"| {' | '.join(header)} |", '|' + '|'.join('--:' if h in right else '---' for h in header) + '|']
    return '\n'.join(lines + [f"| {' | '.join('' if c is None else cell(c) for c in row)} |" for row in rows])


def connect():
    return duckdb.connect(DATABASE, read_only=True)


def fail(message):
    log(f'FAILED: {message}')
    sys.exit(1)
