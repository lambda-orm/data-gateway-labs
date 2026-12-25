"""The workspace of the gateway: the common model with the dialect, the connection and the types of lab.yaml."""
import json
import os
import shutil

import yaml

WORKSPACE = '/workspace'
GATEWAY_USER = 1000

lab = yaml.safe_load(open('/lab.yaml'))
model = yaml.safe_load(open('/model/lambdaORM.yaml'))

types = {entity['name']: {p['name']: p.get('type', 'string') for p in entity['properties']}
         for entity in model['domain']['entities']}
db_types = lab.get('dbTypes') or {}
used = set()
for entity in model['infrastructure']['mappings'][0]['entities']:
    for prop in entity['properties']:
        for key in (f"{entity['name']}.{prop['name']}", types[entity['name']][prop['name']]):
            if key in db_types:
                prop['dbType'] = db_types[key]
                used.add(key)
                break
if unknown := set(db_types) - used:
    raise SystemExit(f'lab.yaml: dbTypes that no property has: {sorted(unknown)}')
model['infrastructure']['sources'][0]['dialect'] = lab['dialect']

if pool := os.environ.get('POOL'):     # the connections of each replica (concurrency)
    lab['connection']['max'] = int(pool)

target = f'{WORKSPACE}/tpch'
os.makedirs(f'{target}/orm_state', exist_ok=True)
with open(f'{target}/lambdaORM.yaml', 'w') as file:
    yaml.safe_dump(model, file, sort_keys=False)
with open(f'{target}/.env', 'w') as file:
    file.write(f"CNN_TPCH={json.dumps(lab['connection'])}\n")
shutil.copy('/model/data-gateway.config.yaml', WORKSPACE)
for folder, _, files in os.walk(WORKSPACE):
    for path in [folder, *(os.path.join(folder, name) for name in files)]:
        os.chown(path, GATEWAY_USER, GATEWAY_USER)
print(f"workspace ready: {lab['dialect']}")
