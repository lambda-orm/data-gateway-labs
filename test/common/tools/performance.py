"""The report of the family performance: the times, the memory and the CPU of each query."""
import csv
import functools
import json
import math
import statistics

from lib import RAW, RESULTS, percentile, read_json, table

UNITS = {'B': 1 / 2**20, 'KiB': 1 / 2**10, 'MiB': 1, 'GiB': 2**10}


@functools.cache
def usage():
    """The CPU the gateway and the database used in each case, with its hours of begin and end"""
    try:
        with open(f'{RAW}/usage.jsonl') as file:
            return {line['id']: line for line in map(json.loads, file)}
    except FileNotFoundError:
        return {}


@functools.cache
def samples():
    """[(hour, container, MB)] of stats.csv"""
    found = []
    try:
        with open(f'{RESULTS}/stats.csv') as file:
            for row in csv.DictReader(file):
                value = (row['memory'] or '').strip()
                unit = next((u for u in ('KiB', 'MiB', 'GiB', 'B') if value.endswith(u)), None)
                if unit:
                    found.append((row['time'], row['container'], float(value.removesuffix(unit)) * UNITS[unit]))
    except FileNotFoundError:
        pass
    return found


def peak(service, used):
    values = [mb for hour, name, mb in samples() if f'-{service}-' in name and used['begin'] <= hour <= used['end']]
    return round(max(values)) if values else None


def judge(case, lines, unsupported, references):
    result = {'id': case['id'], 'category': case['shape'], 'state': 'not run', 'rows': None, 'median': None, 'p95': None,
              'problems': []}
    if reason := unsupported.get(case['id']):
        return result | {'state': 'unsupported', 'reason': reason}
    runs = [line for line in lines if not line.get('end')]
    end = next((line for line in lines if line.get('end')), None)
    expected = references.rows(case['reference'])[0]
    for line in runs:
        if line['error']:
            state, why = 'error', line['error']['message']
        elif line['rows'] != expected['rows']:
            state, why = 'wrong', f"expected {expected['rows']} rows, received {line['rows']}"
        elif not math.isclose(line['checksum'], expected['checksum'], rel_tol=1e-9):
            state, why = 'wrong', f"expected the checksum {expected['checksum']}, received {line['checksum']}"
        else:
            continue
        result['state'] = state
        result['problems'].append({'step': 'run', 'run': line['run'], 'state': state, 'why': why, 'query': case['query'],
                                   'data': case.get('data'), 'operation': case['operation'], 'expected': expected,
                                   'received': line['error'] or {'rows': line['rows'], 'checksum': line['checksum']}})
        return result
    if len(runs) < case['repeat'] or not end:
        return result
    times = [line['ms'] for line in runs]
    median = statistics.median(times)
    size = (read_json('sizes.json') or {}).get(case['id'])
    result |= {
        'state': 'ok', 'rows': expected['rows'], 'median': round(median, 1), 'p95': round(percentile(times, 0.95), 1),
        'min': round(min(times), 1), 'max': round(max(times), 1),
        'firstMs': round(statistics.median(line['firstMs'] for line in runs), 1),
        'rowsPerSecond': round(expected['rows'] / median * 1000),
        'mbPerSecond': round(size / 2**20 / median * 1000, 1) if size else None,
        'peakMb': round(end['peakKb'] / 1024), 'cpuMs': round(end['cpuMs']),
        'cores': round(end['cpuMs'] / end['workMs'], 2),
    }
    if used := usage().get(case['id']):
        result |= {'gatewayCores': round(used['gatewayMs'] / end['workMs'], 2), 'gatewayMb': peak('gateway', used),
                   'databaseCores': round(used['databaseMs'] / end['workMs'], 2), 'databaseMb': peak('database', used)}
    return result


def sections(report):
    done = [c for c in report['cases'] if c['state'] == 'ok']
    if not done:
        return []
    times = ['Rows', 'Median', 'p95', 'Min', 'Max', 'First rows', 'Rows/s', 'MB/s']
    cost = ['Program MB', 'Program cores', 'Gateway MB', 'Gateway cores', 'Database MB', 'Database cores']
    return [
        '## Times', '', 'Milliseconds, after a warm-up. `First rows` is the time to the first batch (`stream`) or to the '
        'whole list (`execute`); `MB/s` counts the JSON of the rows.', '',
        table(['Query', *times], [(c['id'], c['rows'], c['median'], c['p95'], c['min'], c['max'], c['firstMs'], c['rowsPerSecond'],
                                   c['mbPerSecond']) for c in done], times), '',
        '## Memory and CPU', '', 'The highest memory, and the cores in use on average, warm-up included. The program has 2 '
        'cores, the gateway and the database 4 each. The CPU of the program includes its start. Where the cores are close '
        'to 1 (a query is mostly sequential work) or to the ones it has, there is the limit: if it is the gateway or the '
        'database, the time is not the one of the language.', '',
        table(['Query', *cost], [(c['id'], c['peakMb'], c['cores'], c.get('gatewayMb'), c.get('gatewayCores'), c.get('databaseMb'),
                                  c.get('databaseCores')) for c in done], cost), '']
