"""Runs the cases of raw/cases.json with the client of Python: one line of results.jsonl per execution. It does not
decide whether a result is right: that is the step report."""
import json
import os
import time

from lambdaorm_gateway import GatewayError, QueryOptions, connect

RAW = '/results/raw'


def call(client, step):
    query, data = step['query'], step.get('data')
    if step['operation'] == 'executeScript':
        return client.execute_script(query, data)
    if step['operation'] == 'stream':
        options = QueryOptions(batch_size=step.get('options', {}).get('batchSize', 0))
        with client.stream(query, data, options) as stream:
            return [row for batch in stream for row in batch]
    return client.execute(query, data)


def execute(client, step):
    line = {'ms': 0, 'rows': None, 'result': None, 'error': None}
    start = time.perf_counter()
    try:
        line['result'] = call(client, step)
        if isinstance(line['result'], list):
            line['rows'] = len(line['result'])
    except GatewayError as error:
        line['error'] = {'code': str(getattr(error.code, 'value', error.code)), 'message': str(error)}
    except Exception as error:
        line['error'] = {'code': 'unknown', 'message': f'{type(error).__name__}: {error}'}
    line['ms'] = round((time.perf_counter() - start) * 1000, 2)
    return line


def main():
    with open(f'{RAW}/cases.json') as file:
        cases = json.load(file)
    url, key = os.environ['DATA_GATEWAY_URL'], os.environ['DATA_GATEWAY_API_KEY']
    with connect(f'{url}?timeout=60000', api_key=key) as client, open(f'{RAW}/results.jsonl', 'w') as results:
        def write(case, name, run, line):
            results.write(json.dumps({'id': case['id'], 'step': name, 'run': run, **line}, ensure_ascii=False) + '\n')
            results.flush()

        def steps(case, name):
            ok = True
            for run, step in enumerate(case.get(name, []), 1):
                line = execute(client, step)
                ok = ok and not line['error']
                write(case, name, run, {**line, 'result': None} if name == 'setup' else line)
            return ok

        for number, case in enumerate(cases, 1):
            if steps(case, 'setup'):
                repeat = case.get('repeat', 1)
                # the warm-up doesn't count, unless it fails: then the case is not repeated
                line = execute(client, case) if repeat > 1 else None
                for run in range(1, repeat + 1):
                    if not (line and line['error']):
                        line = execute(client, case)
                    write(case, 'run', run, line)
                    if line['error']:
                        break
                steps(case, 'verify')
            steps(case, 'cleanup')
            print(f"[{number}/{len(cases)}] {case['id']}")


main()
