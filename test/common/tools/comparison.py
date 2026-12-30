"""The report of the family comparison: the same queries with each variant of lab.yaml (client, hibernate…), side by side."""
import performance
from lib import lab, read_json, table

BASE = lab().get('base', 'hibernate')      # the others are compared with it
WHAT = {'client': 'λORM with its common client', 'lambdaorm': 'λORM inside the program, without the gateway',
        'jpa': 'λORM with its provider of JPA', 'hibernate': 'Hibernate', 'prisma': 'Prisma',
        'typeorm': 'TypeORM', 'sqlalchemy': 'SQLAlchemy', 'efcore': 'Entity Framework Core', 'gorm': 'GORM', 'diesel': 'Diesel',
        'seaorm': 'SeaORM'}
CATEGORIES = {'read': 'Reads', 'heavy': 'Heavy queries', 'group': 'Groups', 'join': 'Joins', 'include': 'Includes',
              'deep': 'Includes of many levels', 'concurrent': 'Concurrency',
              'small': 'One by one', 'many': 'Many in one transaction', 'threads': 'From several threads'}


def judge(case, lines, unsupported, references):
    result = performance.judge(case, lines, unsupported, references) | {
        'category': case['category'], 'name': case['id'].rsplit('/', 1)[0], 'variant': case['variant'], 'what': case['what']}
    if result['state'] != 'ok':
        return result
    end = next(line for line in lines if line.get('end'))
    used = performance.usage().get(case['id']) or {}
    # the CPU of an execution, wherever it is used: an ORM has no gateway, but its work is in the program
    result |= {'trips': round(end['trips'], 1), 'programCpu': round(end['cpuEachMs'], 2)}
    for service in ('gateway', 'database'):
        result[f'{service}Cpu'] = round(used.get(f'{service}Ms', 0) / end['executions'], 2)
    result['cpu'] = round(result['programCpu'] + result['gatewayCpu'] + result['databaseCpu'], 2)
    if 'count' in case:     # the program prepares and checks the rows in the database: its CPU is not only the one of the writes
        result['databaseCpu'], result['cpu'] = None, round(result['programCpu'] + result['gatewayCpu'], 2)
    elif 'threads' in case:
        line = lines[0]
        result |= {k: round(line[k], 1) for k in ('callsPerSecond', 'p50', 'p95', 'p99', 'programCores')}
        result |= {'threads': case['threads'], 'calls': line['calls'], 'wrongCalls': line['wrong'], 'failedCalls': line['failed']}
        if line['wrong']:
            result['state'] = 'wrong'
            result['problems'].append({'step': 'run', 'run': 1, 'state': 'wrong', 'query': '', 'data': None, 'operation': 'execute',
                                       'why': f"{line['wrong']} of {line['calls']} calls gave another result under load"})
    return result


def times(one, base):
    """How many times the time of the base: 2.0 is the double, 0.5 the half"""
    return f'{one / base:.2f}×' if one is not None and base else None


def sections(report):
    variants = list(dict.fromkeys(c['variant'] for c in report['cases']))
    names = dict.fromkeys(c['name'] for c in report['cases'])
    found = {(c['name'], c['variant']): c for c in report['cases']}
    others = [v for v in variants if v != BASE]

    def value(name, variant, field):
        case = found.get((name, variant), {})
        return case.get(field) if case.get('state') == 'ok' else None

    def shown(name, variant, field):
        case = found.get((name, variant), {})
        return case.get(field) if case.get('state') == 'ok' else case.get('state')

    lines = [', '.join(f'`{v}` is {WHAT.get(v, v)}' for v in variants)
             + ('. All go straight to the database.' if 'lambdaorm' in variants else
                '. λORM goes through its gateway; the others, straight to the database.'), '']
    for category, title in CATEGORIES.items():
        here = [n for n in names if any(found[n, v]['category'] == category for v in variants if (n, v) in found)]
        if not here:
            continue
        lines += [f'## {title}', '']
        if category == 'concurrent':
            header = ['Threads', 'Variant', 'Calls/s', 'p50 (ms)', 'p95 (ms)', 'p99 (ms)', 'Failed', 'Program cores', 'Gateway cores',
                      'Database cores', 'CPU of a call (ms)']
            lines += ['Calls per second is better when it is higher.', '', table(header, [
                (n.rsplit('.', 1)[1], v, *(shown(n, v, f) for f in ('callsPerSecond', 'p50', 'p95', 'p99', 'failedCalls', 'programCores',
                                                                  'gatewayCores', 'databaseCores', 'cpu')))
                for n in here for v in variants if (n, v) in found], [h for h in header if h != 'Variant']), '']
            continue
        header = ['Query', 'What it does', 'Rows', *(f'{v} (ms)' for v in variants), *(f'{v} / {BASE}' for v in others)]
        lines += ['The median, in milliseconds.', '', table(header, [
            (n, found[n, variants[0]]['what'] if (n, variants[0]) in found else '',
             next((r for v in variants if (r := value(n, v, 'rows')) is not None), None), *(shown(n, v, 'median') for v in variants),
             *(times(value(n, v, 'median'), value(n, BASE, 'median')) for v in others)) for n in here], header[2:]), '']
    timed = [n for n in names if not n.startswith('concurrent')]
    header = ['Query', *(f'{v} {what}' for what in ('trips', 'CPU (ms)', 'MB') for v in variants)]
    lines += ['## Trips, CPU and memory', '', 'Of one execution. `trips` are the requests to the gateway, or the statements that '
              'the ORM sends (Hibernate, with a batch, sends each one once for 50 rows). The CPU adds the one of the program, the gateway and the database (in the writes, without the database). `MB` is the '
              'highest memory of the program.', '',
              table(header, [(n, *(value(n, v, f) for f in ('trips', 'cpu', 'peakMb') for v in variants)) for n in timed], header[1:]), '']
    java = 'hibernate' in variants
    lines += ['## The queries', '', 'Of λORM for `client`, and the JPQL of `jpa` and `hibernate`.' if java else
              'The ones of λORM. The ones of each ORM are in its program, in `app/`.', '']
    for case in {c['id'].rsplit('/', 1)[0]: c for c in read_json('cases.json', [])}.values():
        lines += [f"### {case['id'].rsplit('/', 1)[0]}", '']
        for query in case.get('operations', [case]):
            if 'name' in query:
                lines += [f"{query['name']}:", '']
            lines += ['```text', query['query']]
            for key in ('jpql', 'hibernate') if java else ():
                texts = query.get(key) or []
                lines += [f"{'JPQL' if key == 'jpql' else 'JPQL of hibernate'}: {t}" for t in ([texts] if isinstance(texts, str) else texts)]
            lines += ['```', '']
    return lines
