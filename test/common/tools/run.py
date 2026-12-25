"""The step run of the dialects: every case with dgw. One line of results.jsonl per execution, as the programs of the
clients write them; it does not decide whether a result is right (report.py does)."""
import json
import re

from lib import RAW, dgw, lab, log, read_json, settle

OPERATIONS = {'execute': 'execute', 'stream': 'stream', 'executeScript': 'script'}


def execute(step, timeout):
    """One execution: its milliseconds, rows, result and error"""
    args = [OPERATIONS[step['operation']], step['query'], '--compact']
    if 'data' in step:
        args += ['-d', '-']
    if batch := step.get('options', {}).get('batchSize'):
        args += ['--batch-size', str(batch)]
    stdin = json.dumps(step['data'], ensure_ascii=False) if 'data' in step else None
    out, error, ms = dgw(*args, stdin=stdin, timeout=timeout)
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
    cases, settings = read_json('cases.json'), lab()
    timeout = settings.get('timeout', 60)   # seconds of each execution
    with open(f'{RAW}/results.jsonl', 'w') as results:
        def write(case, name, number, line):
            results.write(json.dumps({'id': case['id'], 'step': name, 'run': number, **line}, ensure_ascii=False) + '\n')
            results.flush()

        for number, case in enumerate(cases, 1):
            ready = True
            for index, step in enumerate(case.get('setup', []), 1):
                line = execute(step, timeout)
                write(case, 'setup', index, {**line, 'result': None})
                ready = ready and not line['error']
            if case.get('setup'):
                settle(settings)
            if ready:
                repeat = case.get('repeat', 1)
                # the warm-up doesn't count, unless it fails: then the case is not repeated
                line = execute(case, timeout) if repeat > 1 else None
                for index in range(1, repeat + 1):
                    if not (line and line['error']):
                        line = execute(case, timeout)
                    write(case, 'run', index, line)
                    if line['error']:
                        break
                if case.get('verify'):
                    settle(settings)
                for index, step in enumerate(case.get('verify', []), 1):
                    write(case, 'verify', index, execute(step, timeout))
            # each case has its own keys: an engine that only deletes by key can leave them
            if case.get('cleanup') and settings.get('cleanup', True):
                settle(settings)
                for index, step in enumerate(case['cleanup'], 1):
                    write(case, 'cleanup', index, execute(step, timeout))
            log(f"[{number}/{len(cases)}] {case['id']}")


main()
