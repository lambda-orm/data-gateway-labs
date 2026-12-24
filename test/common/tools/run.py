"""The step run of the dialects: every case with dgw. One line of results.jsonl per execution, as the programs of the
clients write them; it does not decide whether a result is right (report.py does)."""
import json
import re

from lib import RAW, dgw, log, read_json

OPERATIONS = {'execute': 'execute', 'stream': 'stream', 'executeScript': 'script'}


def execute(step):
    """One execution: its milliseconds, rows, result and error"""
    args = [OPERATIONS[step['operation']], step['query'], '--compact']
    if 'data' in step:
        args += ['-d', '-']
    if batch := step.get('options', {}).get('batchSize'):
        args += ['--batch-size', str(batch)]
    stdin = json.dumps(step['data'], ensure_ascii=False) if 'data' in step else None
    out, error, ms = dgw(*args, stdin=stdin)
    line = {'ms': round(ms, 2), 'rows': None, 'result': None, 'error': None}
    if error:
        # dgw: unique (ExecutionError, 409, db 23505): the message
        code = re.match(r'dgw: (\w+) \(', error)
        line['error'] = {'code': code[1] if code else 'unknown', 'message': error}
        return line
    if step['operation'] == 'stream':
        line['result'] = [json.loads(row) for row in out.splitlines() if row]
    else:
        line['result'] = json.loads(out) if out.strip() else None
    if isinstance(line['result'], list):
        line['rows'] = len(line['result'])
    return line


def main():
    cases = read_json('cases.json')
    with open(f'{RAW}/results.jsonl', 'w') as results:
        def write(case, name, number, line):
            results.write(json.dumps({'id': case['id'], 'step': name, 'run': number, **line}, ensure_ascii=False) + '\n')
            results.flush()

        for number, case in enumerate(cases, 1):
            ready = True
            for index, step in enumerate(case.get('setup', []), 1):
                line = execute(step)
                write(case, 'setup', index, {**line, 'result': None})
                ready = ready and not line['error']
            if ready:
                repeat = case.get('repeat', 1)
                if repeat > 1:
                    execute(case)   # the warm-up: it doesn't count
                for index in range(1, repeat + 1):
                    write(case, 'run', index, execute(case))
                for index, step in enumerate(case.get('verify', []), 1):
                    write(case, 'verify', index, execute(step))
            for index, step in enumerate(case.get('cleanup', []), 1):
                write(case, 'cleanup', index, execute(step))
            log(f"[{number}/{len(cases)}] {case['id']}")


main()
