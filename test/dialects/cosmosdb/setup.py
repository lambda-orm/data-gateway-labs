"""Creates the database tpch and its container lambdaorm in the emulator, signed with its well known key."""
import base64
import email.utils
import hashlib
import hmac
import json
import time
import urllib.error
import urllib.parse
import urllib.request

KEY = 'C2y6yDjf5/R+ob0N8A7Cgv30VRDJIWEHLM+4QDU5DE2nQ9nDuVTqobD4b8mGGyPMbIZnqyMsEcaGQy67XJHAUA=='


def create(kind, parent, body):
    date = email.utils.formatdate(usegmt=True)
    text = f'post\n{kind}\n{parent}\n{date.lower()}\n\n'
    signature = base64.b64encode(hmac.new(base64.b64decode(KEY), text.encode(), hashlib.sha256).digest()).decode()
    request = urllib.request.Request(
        f"http://database:8081/{f'{parent}/' if parent else ''}{kind}", json.dumps(body).encode(),
        {'authorization': urllib.parse.quote(f'type=master&ver=1.0&sig={signature}', safe=''), 'x-ms-date': date,
         'x-ms-version': '2018-12-31', 'content-type': 'application/json'})
    for _ in range(60):
        try:
            urllib.request.urlopen(request, timeout=10)
            return
        except urllib.error.HTTPError as error:
            if error.code == 409:
                return      # it exists
            problem = f'{error.code} {error.read()[:300]}'
        except OSError as error:
            problem = error     # the emulator is starting
        time.sleep(2)
    raise SystemExit(f'{kind}: {problem}')


create('dbs', '', {'id': 'tpch'})
create('colls', 'dbs/tpch', {'id': 'lambdaorm', 'partitionKey': {'paths': ['/pk'], 'kind': 'Hash'}})
