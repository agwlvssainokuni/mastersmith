# Copyright 2026 agwlvssainokuni
#
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy of the License at
#
#     http://www.apache.org/licenses/LICENSE-2.0
#
# Unless required by applicable law or agreed to in writing, software
# distributed under the License is distributed on an "AS IS" BASIS,
# WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
# See the License for the specific language governing permissions and
# limitations under the License.
"""HTTP の API の振る舞いの比べ（差分テスト）の筋書き。

使い方: python3 scenario.py <BASE> <MAILPIT_URL> <custom.yaml> <out.json>

起動したばかりのアプリ（空の内部DB、初期管理者 admin@example.com / admin-password-123、
見本の対象DB）に、同じ順で要求を送り、要求と応答をすべて out.json に書きます。
"""
import http.client
import json
import os
import re
import sys
import time
import urllib.parse
import urllib.request

HERE = os.path.dirname(os.path.abspath(__file__))
for d in (os.path.join(HERE, '..', 'handover'), HERE):
    if os.path.exists(os.path.join(d, 'client.py')):
        sys.path.insert(0, d)
        break
from client import Client  # noqa: E402  scripts/handover/client.py

BASE, MAILPIT, CUSTOM_YAML, OUT = sys.argv[1:5]
U = urllib.parse.urlsplit(BASE)
ADMIN = ('admin@example.com', 'admin-password-123')
SKIP_HEADERS = {'date', 'content-length', 'keep-alive', 'connection', 'transfer-encoding'}

records = []
_step = ['']
SESSIONS = []


def step(name):
    """段を変える。アクセストークンの期限（既定 5 分）で筋書きが崩れないよう、段の頭で
    リフレッシュトークンを持つ利用者のトークンを取り直す（記録しない。両方のアプリで同じ順に行う）。"""
    _step[0] = name
    for s in SESSIONS:
        if s.token and s.cookies.get('mastersmith_refresh'):
            st, b = s.raw('POST', '/api/auth/session/refresh', silent=True)
            if st == 200:
                s.token = b['accessToken']


def _decode(ctype, raw):
    if raw is None or raw == b'':
        return None
    ct = (ctype or '').lower()
    try:
        text = raw.decode('utf-8')
    except UnicodeDecodeError:
        return {'binaryLength': len(raw)}
    if 'json' in ct:
        try:
            return json.loads(text)
        except ValueError:
            return {'invalidJson': text[:2000]}
    if 'html' in ct:
        m = re.search(r'<title>(.*?)</title>', text, re.S)
        return {'html': True, 'title': m.group(1) if m else None, 'hasRoot': 'id="root"' in text}
    if 'javascript' in ct or 'css' in ct:
        return {'asset': True, 'length': len(raw)}
    return text[:20000]


class Session(Client):
    """scripts/handover/client.py の Client を、記録つき・Cookie を自分で持つ形に広げたもの。

    リフレッシュトークンの Cookie は Secure のため、http では http.cookiejar が送らない。
    ここでは Set-Cookie を自分で読み、更新・ログアウトにだけ送る。
    """

    def __init__(self, name):
        super().__init__()
        self.name = name
        self.cookies = {}
        SESSIONS.append(self)

    def raw(self, method, path, body=None, ctype='application/json', headers=None, origin=True,
            auth=True, cookie=None, chunked=False, note=None, silent=False):
        h = {}
        if origin is True:
            h['Origin'] = BASE
        elif origin:
            h['Origin'] = origin
        if auth and self.token:
            h['Authorization'] = 'Bearer ' + self.token
        if cookie is None and path.startswith('/api/auth/session') and self.cookies:
            cookie = '; '.join(f'{k}={v}' for k, v in self.cookies.items())
        if cookie:
            h['Cookie'] = cookie
        data = None
        if body is not None:
            data = body if isinstance(body, (bytes, bytearray)) else (
                body.encode() if isinstance(body, str) else json.dumps(body, ensure_ascii=False).encode())
            if ctype:
                h['Content-Type'] = ctype
        h.update(headers or {})
        conn = http.client.HTTPConnection(U.hostname, U.port, timeout=60)
        try:
            if chunked and data is not None:
                def gen():
                    for i in range(0, len(data), 8192):
                        yield data[i:i + 8192]
                conn.request(method, path, gen(), h, encode_chunked=True)
            else:
                conn.request(method, path, data, h)
            r = conn.getresponse()
            raw = r.read()
            hdrs = {}
            setc = []
            for k, v in r.getheaders():
                lk = k.lower()
                if lk in SKIP_HEADERS:
                    continue
                if lk == 'set-cookie':
                    setc.append(v)
                    continue
                hdrs[lk] = v if lk not in hdrs else hdrs[lk] + ' || ' + v
            if setc:
                hdrs['set-cookie'] = setc
            for c in setc:
                nv = c.split(';', 1)[0]
                k, _, v = nv.partition('=')
                if v:
                    self.cookies[k.strip()] = v
                else:
                    self.cookies.pop(k.strip(), None)
            status = r.status
        finally:
            conn.close()
        parsed = _decode(hdrs.get('content-type'), raw)
        if silent:
            return status, parsed
        reqbody = None
        if data is not None:
            reqbody = (data.decode('utf-8', 'replace')[:300] + (f'...(+{len(data) - 300} bytes)' if len(data) > 300 else ''))
        records.append({
            'step': _step[0], 'n': len(records), 'session': self.name, 'method': method, 'path': path,
            'reqHeaders': {k: (v if k != 'Authorization' else 'Bearer <token>') for k, v in h.items()
                           if k not in ('Cookie',)} | ({'Cookie': '<cookie>'} if 'Cookie' in h else {}),
            'reqBody': reqbody, 'chunked': chunked, 'note': note,
            'status': status, 'headers': hdrs, 'body': parsed})
        return status, parsed

    # Client.call と同じ形（login が使う）
    def call(self, method, path, body=None, ctype='application/json', headers=None):
        return self.raw(method, path, body, ctype, headers)


def mail_clear():
    req = urllib.request.Request(MAILPIT + '/api/v1/messages', method='DELETE')
    urllib.request.urlopen(req).read()


def mail_token(to):
    for _ in range(30):
        msgs = json.load(urllib.request.urlopen(MAILPIT + '/api/v1/messages'))['messages'] or []
        for m in msgs:
            if any(t['Address'] == to for t in m['To']):
                body = json.load(urllib.request.urlopen(f"{MAILPIT}/api/v1/message/{m['ID']}"))
                tok = re.search(r'#token=([A-Za-z0-9_-]{43})', body['Text'])
                urllib.request.urlopen(urllib.request.Request(
                    MAILPIT + '/api/v1/messages', data=json.dumps({'IDs': [m['ID']]}).encode(),
                    method='DELETE', headers={'Content-Type': 'application/json'})).read()
                records.append({'step': _step[0], 'n': len(records), 'session': 'mailpit', 'method': 'MAIL',
                                'path': to, 'status': 0, 'headers': {},
                                'body': {'subject': body['Subject'], 'from': body['From']['Address'],
                                         'textHasToken': bool(tok),
                                         'urlPrefix': re.sub(r'#token=.*', '#token=', re.search(
                                             r'https?://\S+', body['Text']).group(0)) if tok else None}})
                return tok.group(1) if tok else None
        time.sleep(0.5)
    raise RuntimeError('mail not found: ' + to)


def main():
    mail_clear()
    anon = Session('anon')
    admin = Session('admin')

    # ---------------- platform（未認証） ----------------
    step('platform.anon')
    anon.raw('GET', '/actuator/health', origin=False)
    anon.raw('GET', '/actuator', origin=False)
    anon.raw('GET', '/actuator/info', origin=False)
    anon.raw('GET', '/actuator/env', origin=False)
    anon.raw('GET', '/actuator/health/db', origin=False)
    anon.raw('GET', '/api/appearance', origin=False)
    anon.raw('GET', '/api/me/preferences', origin=False)
    anon.raw('GET', '/api/me/preferences?x=1', origin=False, headers={'Accept-Language': 'en'})
    anon.raw('GET', '/api/no-such-api', origin=False)
    anon.raw('GET', '/api/admin/check', origin=False)
    anon.raw('GET', '/api/problems/validation-failed', origin=False)
    anon.raw('GET', '/api/problems/validation-failed', origin=False, headers={'Accept-Language': 'en-US,en;q=0.9'})
    anon.raw('GET', '/api/problems/no-such-problem', origin=False)
    anon.raw('GET', '/api/problems/validation-failed', origin=False, headers={'Accept': 'text/html'})
    anon.raw('GET', '/api/problems/validation-failed', origin=False, headers={'Accept': 'text/html;q=0.5, application/json'})
    anon.raw('GET', '/api/problems/access-denied', origin=False, headers={'Accept': '*/*', 'Accept-Language': 'fr-FR, en;q=0.5, ja;q=0.8'})
    anon.raw('GET', '/api/problems/dsl-invalid', origin=False, headers={'Accept-Language': 'en;q=0, ja;q=0.1'})
    anon.raw('GET', '/api/problems/business-row-not-found', origin=False, headers={'Accept-Language': 'en;q=abc'})
    anon.raw('GET', '/api/problems/VALIDATION_FAILED', origin=False)
    anon.raw('GET', '/api/problems/validation-failed', origin=False, headers={'Authorization': 'Bearer broken'})
    anon.raw('GET', '/', origin=False)
    st, idx = anon.raw('GET', '/no-such-screen', origin=False)
    anon.raw('GET', '/login', origin=False)
    anon.raw('GET', '/apis', origin=False)
    anon.raw('GET', '/admin/users', origin=False)
    anon.raw('GET', '/assets/no-such-file.js', origin=False)
    html = urllib.request.urlopen(BASE + '/').read().decode()
    for ext in ('js', 'css'):
        found = re.findall(r'/assets/[^"\']+\.' + ext, html)
        if found:
            anon.raw('GET', found[0], origin=False, note='asset from index.html')
    anon.raw('HEAD', '/', origin=False)
    anon.raw('GET', '/favicon.ico', origin=False)
    anon.raw('GET', '/register', origin=False)
    anon.raw('GET', '/error', origin=False)
    anon.raw('POST', '/error', origin=False)
    anon.raw('GET', '/api/admin/..;/secret', origin=False)
    anon.raw('GET', '/api/admin/./check', origin=False)
    anon.raw('GET', '/api//admin/check', origin=False)
    anon.raw('GET', '/api/admin;x/check', origin=False)
    anon.raw('GET', '/api/Admin/check', origin=False)
    anon.raw('GET', '/api/admin', origin=False)
    anon.raw('OPTIONS', '/api/me/preferences', origin='https://other.example.com',
             headers={'Access-Control-Request-Method': 'GET'})
    anon.raw('PUT', '/api/me/preferences', b'x' * 2000000, ctype='application/json', origin=False)
    anon.raw('POST', '/api/registration/other', {}, origin=False)
    anon.raw('GET', '/api/registration/verify', origin=False)
    anon.raw('GET', '/api/auth/login', origin=False)
    anon.raw('GET', '/api/me/preferences', origin=False, headers={'Authorization': 'Bearer abc.def.ghi'})

    # ---------------- auth ----------------
    step('auth.login')
    anon.raw('POST', '/api/auth/login', {'email': '', 'password': ''}, origin=False)
    anon.raw('POST', '/api/auth/login', {'email': '   ', 'password': 'x'}, origin=False)
    anon.raw('POST', '/api/auth/login', {}, origin=False)
    anon.raw('POST', '/api/auth/login', {'email': 'admin@example.com'}, origin=False)
    anon.raw('POST', '/api/auth/login', '{"email":', origin=False)
    anon.raw('POST', '/api/auth/login', '', origin=False)
    anon.raw('POST', '/api/auth/login', '[]', origin=False)
    anon.raw('POST', '/api/auth/login', '{"email":1,"password":2}', origin=False)
    anon.raw('POST', '/api/auth/login', 'email=a&password=b', ctype='application/x-www-form-urlencoded', origin=False)
    anon.raw('POST', '/api/auth/login', 'x', ctype='text/plain', origin=False)
    anon.raw('POST', '/api/auth/login', {'email': 'nobody@example.com', 'password': 'whatever-123'}, origin=False)
    anon.raw('POST', '/api/auth/login', {'email': 'admin@example.com', 'password': 'wrong-password'}, origin=False,
             headers={'Accept-Language': 'en'})
    anon.raw('POST', '/api/auth/login', {'email': 'admin@example.com', 'password': 'a' * 73}, origin=False)
    anon.raw('PUT', '/api/auth/login', {}, origin=False)
    st, b = admin.raw('POST', '/api/auth/login', {'email': ' ADMIN@Example.COM ', 'password': ADMIN[1]}, origin=False)
    admin.token = b['accessToken']
    first_cookie = dict(admin.cookies)

    step('auth.session')
    admin.raw('GET', '/api/admin/check')
    admin.raw('HEAD', '/api/admin/check')
    admin.raw('OPTIONS', '/api/admin/roles')
    admin.raw('HEAD', '/api/admin/roles')
    admin.raw('OPTIONS', '/api/admin/roles', origin='https://other.example.com',
              headers={'Access-Control-Request-Method': 'POST'})
    admin.raw('GET', '/api/admin/roles/abc', headers={'Accept-Language': 'en-US,en;q=0.9'})
    admin.raw('POST', '/api/admin/check')
    admin.raw('POST', '/api/auth/session/refresh', origin=False)
    admin.raw('POST', '/api/auth/session/refresh', origin='http://evil.example.com')
    admin.raw('POST', '/api/auth/session/refresh', origin=BASE.upper())
    anon.raw('POST', '/api/auth/session/refresh', cookie='mastersmith_refresh=' + first_cookie['mastersmith_refresh'],
             note='reuse of the first (rotated) cookie')
    admin.raw('POST', '/api/auth/session/refresh', headers={'Authorization': 'Bearer broken.token.x'})
    st, b = admin.raw('POST', '/api/auth/session/refresh')
    if st == 200:
        admin.token = b['accessToken']
    anon.raw('POST', '/api/auth/session/refresh')
    anon.raw('POST', '/api/auth/session/refresh', cookie='mastersmith_refresh=no-such-token')
    anon.raw('POST', '/api/auth/session/refresh', cookie='mastersmith_refresh=')
    anon.raw('GET', '/api/auth/session/refresh')
    anon.raw('POST', '/api/auth/session/logout')
    anon.raw('POST', '/api/auth/session/logout', origin=False)
    other = Session('admin2')
    st, b = other.raw('POST', '/api/auth/login', {'email': ADMIN[0], 'password': ADMIN[1]}, origin=False)
    other.token = b['accessToken']
    other.raw('POST', '/api/auth/session/logout', origin='http://evil.example.com')
    other.raw('POST', '/api/auth/session/logout')
    other.raw('POST', '/api/auth/session/logout')
    other.raw('POST', '/api/auth/session/refresh')
    other.raw('GET', '/api/admin/check')

    # ---------------- me ----------------
    step('me.preferences')
    admin.raw('GET', '/api/me/preferences')
    admin.raw('PUT', '/api/me/preferences', {'displayName': ' 管理者 ', 'language': 'en', 'theme': 'dark',
                                             'fontSize': 'lg', 'displayTimeZone': 'Asia/Tokyo'})
    admin.raw('PUT', '/api/me/preferences', {'displayName': '管理者', 'language': 'ja', 'theme': 'system',
                                             'fontSize': 'md'})
    admin.raw('GET', '/api/me/preferences')
    admin.raw('PUT', '/api/me/preferences', {'displayName': '', 'language': 'JA', 'theme': 'dark',
                                             'fontSize': 'xl', 'displayTimeZone': '+09:00'})
    admin.raw('PUT', '/api/me/preferences', {'displayName': '山田\n太郎', 'language': ' ja', 'theme': 'auto',
                                             'fontSize': '', 'displayTimeZone': 'asia/tokyo'})
    admin.raw('PUT', '/api/me/preferences', {'displayName': 'a' * 255, 'language': 'fr', 'theme': None,
                                             'fontSize': 'sm', 'displayTimeZone': 9})
    admin.raw('PUT', '/api/me/preferences', {'displayName': '​', 'language': 'en', 'theme': 'light',
                                             'fontSize': 'sm', 'displayTimeZone': {}})
    admin.raw('PUT', '/api/me/preferences', {'displayName': 'x', 'language': 'en', 'theme': 'light',
                                             'fontSize': 'sm', 'displayTimeZone': 'A' * 65})
    admin.raw('PUT', '/api/me/preferences', {})
    admin.raw('PUT', '/api/me/preferences', '{"displayName":')
    admin.raw('PUT', '/api/me/preferences', 'x', ctype='text/plain')
    admin.raw('PUT', '/api/me/preferences', {'displayName': '管理者', 'language': 'ja', 'theme': 'system',
                                             'fontSize': 'md', 'displayTimeZone': None, 'admin': False,
                                             'email': 'x@example.com'})
    admin.raw('PUT', '/api/me/preferences', b'{"displayName":"' + b'a' * 1048600 + b'"}')
    admin.raw('PUT', '/api/me/preferences', b' ' * 1048576, note='exactly 1MB of spaces')
    admin.raw('PUT', '/api/me/preferences', b' ' * 1048577, note='1MB+1')
    admin.raw('PUT', '/api/me/preferences', b' ' * 1048577, chunked=True, note='1MB+1 chunked')
    admin.raw('DELETE', '/api/me/preferences')
    admin.raw('GET', '/api/me/preferences', headers={'Accept': 'image/png'})

    step('me.password')
    admin.raw('POST', '/api/me/password', {'currentPassword': '', 'newPassword': 'short', 'newPasswordConfirmation': 'x'})
    admin.raw('POST', '/api/me/password', {})
    admin.raw('POST', '/api/me/password', {'currentPassword': 'wrong-password', 'newPassword': 'new-password-123',
                                           'newPasswordConfirmation': 'new-password-123'})
    admin.raw('POST', '/api/me/password', {'currentPassword': 'a' * 73, 'newPassword': 'new-password-123',
                                           'newPasswordConfirmation': 'new-password-123'})
    admin.raw('POST', '/api/me/password', {'currentPassword': ADMIN[1], 'newPassword': 'a' * 73,
                                           'newPasswordConfirmation': 'a' * 73})
    admin.raw('POST', '/api/me/password', {'currentPassword': ADMIN[1], 'newPassword': 'あ' * 25,
                                           'newPasswordConfirmation': 'あ' * 25})
    admin.raw('POST', '/api/me/password', {'currentPassword': ADMIN[1], 'newPassword': 'new-password-123',
                                           'newPasswordConfirmation': 'new-password-123 '})
    admin.raw('POST', '/api/me/password', {'currentPassword': ADMIN[1], 'newPassword': ADMIN[1],
                                           'newPasswordConfirmation': ADMIN[1]})

    step('me.workrole.nav.perm (no dsl, no roles)')
    admin.raw('GET', '/api/me/work-role')
    admin.raw('PUT', '/api/me/work-role', {})
    admin.raw('PUT', '/api/me/work-role', {'roleId': None})
    admin.raw('PUT', '/api/me/work-role', {'roleId': 999})
    admin.raw('PUT', '/api/me/work-role', {'roleId': 'abc'})
    admin.raw('PUT', '/api/me/work-role', {'roleId': '1'})
    admin.raw('PUT', '/api/me/work-role', {'roleId': 1.5})
    admin.raw('GET', '/api/me/navigation')
    admin.raw('GET', '/api/me/permissions/schemas')
    admin.raw('GET', '/api/me/permissions/tables')
    admin.raw('GET', '/api/me/permissions/tables?schema=')
    admin.raw('GET', '/api/me/permissions/tables?schema=sample')
    admin.raw('GET', '/api/me/permissions/columns?table=emp')
    admin.raw('GET', '/api/me/permissions/columns?schema=sample')
    admin.raw('GET', '/api/me/table-access')

    # ---------------- business（DSL 未適用） ----------------
    step('biz.no-dsl')
    admin.raw('POST', '/api/tables/definition', {'schema': 'sample', 'table': 'dept'})
    admin.raw('POST', '/api/tables/definition', {'schema': 'sample', 'table': 'dept', 'purpose': 'view'})
    admin.raw('POST', '/api/tables/rows/search', {'schema': 'sample', 'table': 'dept'})
    admin.raw('POST', '/api/tables/reference/rows', {'schema': 'sample', 'table': 'emp', 'column': 'dept_code', 'value': 'D1'})
    admin.raw('POST', '/api/tables/rows', {'schema': 'sample', 'table': 'dept', 'values': {}})

    # ---------------- roles（DSL 未適用） ----------------
    step('roles.no-dsl')
    admin.raw('GET', '/api/admin/roles')
    admin.raw('POST', '/api/admin/roles', {'name': 'early'})
    admin.raw('GET', '/api/admin/roles/1/permissions/schemas')
    admin.raw('PUT', '/api/admin/roles/1/permissions', {'scope': {'schemaName': 'sample'},
                                                        'entries': [{'schemaName': 'sample', 'main': 'READ'}]})
    admin.raw('POST', '/api/admin/roles/1/permissions/clear', {'targets': [{'schemaName': 'sample'}]})
    admin.raw('GET', '/api/admin/role-transfer/export')
    admin.raw('POST', '/api/admin/role-transfer/check', 'version: 1\nroles: {}\n', ctype='application/yaml')
    admin.raw('DELETE', '/api/admin/roles/1')

    # ---------------- DSL ----------------
    step('dsl.empty')
    admin.raw('GET', '/api/admin/dsl/status')
    admin.raw('GET', '/api/admin/dsl/preview')
    admin.raw('DELETE', '/api/admin/dsl/preview')
    admin.raw('GET', '/api/admin/dsl/preview/download')
    admin.raw('GET', '/api/admin/dsl/applied/download')
    admin.raw('GET', '/api/admin/dsl/history')
    admin.raw('POST', '/api/admin/dsl/apply', {'previewId': '00000000-0000-4000-8000-000000000000'})
    admin.raw('POST', '/api/admin/dsl/apply', {'previewId': 'abc'})
    admin.raw('POST', '/api/admin/dsl/apply', {})
    admin.raw('POST', '/api/admin/dsl/apply', '{"previewId":')
    admin.raw('POST', '/api/admin/dsl/apply', 'x', ctype='text/plain')
    admin.raw('POST', '/api/admin/dsl/history/abc/restore')
    admin.raw('POST', '/api/admin/dsl/history/00000000-0000-4000-8000-000000000000/restore')

    step('dsl.generate')
    st, gen = admin.raw('POST', '/api/admin/dsl/preview/generate')
    gen_id = gen.get('previewId') if isinstance(gen, dict) else None
    admin.raw('GET', '/api/admin/dsl/status')
    admin.raw('GET', '/api/admin/dsl/preview')
    admin.raw('GET', '/api/admin/dsl/preview', headers={'Accept-Language': 'en'})
    st, gen_yaml = admin.raw('GET', '/api/admin/dsl/preview/download')

    step('dsl.invalid-submit')
    good = open(CUSTOM_YAML, encoding='utf-8').read()
    bad = {
        'syntax': 'version: 2\nmenus: [\n',
        'multidoc': 'version: 2\n---\nversion: 2\n',
        'keyNotScalar': '? [a, b]\n: 1\n',
        'tooDeep': 'version: 2\nx: ' + '[' * 50 + ']' * 50 + '\n',
        'depth50': 'version: 2\nx: ' + '[' * 49 + ']' * 49 + '\n',
        'tag': 'version: !!int 2\n',
        'customTag': 'version: 2\nlabel: !custom {ja: a, en: b}\n',
        'dupKey': 'version: 2\nversion: 2\n',
        'unknownKey': 'version: 2\nmenus: []\nschemas: {}\nfoo: 1\n',
        'version1': 'version: 1\nmenus: []\nschemas: {}\n',
        'version3': 'version: 3\n',
        'versionStr': 'version: "2"\n',
        'version2.0': 'version: 2.0\n',
        'noVersion': 'menus: []\n',
        'empty': '',
        'semantic': good.replace('order: 2\n', 'order: 1\n', 1),
        'longLine': 'version: 2\n# ' + 'x' * 65536 + '\n',
        'aliases': 'version: 2\na: &a [1]\nb: [' + ', '.join(['*a'] * 101) + ']\n',
    }
    for k, v in bad.items():
        admin.raw('POST', '/api/admin/dsl/preview?source=PASTE', v, ctype='application/yaml', note=k)
    admin.raw('POST', '/api/admin/dsl/preview?source=UPLOAD', b'version: 2\n\xc3\x28\n', ctype='application/yaml',
              note='bad utf-8')
    admin.raw('POST', '/api/admin/dsl/preview?source=PASTE', bad['semantic'], ctype='application/yaml',
              headers={'Accept-Language': 'en'}, note='semantic en')
    admin.raw('POST', '/api/admin/dsl/preview?source=RESTORE', good, ctype='application/yaml')
    admin.raw('POST', '/api/admin/dsl/preview', good, ctype='application/yaml')
    admin.raw('POST', '/api/admin/dsl/preview?source=paste', good, ctype='application/yaml')
    admin.raw('POST', '/api/admin/dsl/preview?source=PASTE', good, ctype='text/plain')
    admin.raw('POST', '/api/admin/dsl/preview?source=PASTE', good, ctype='application/x-yaml')
    admin.raw('POST', '/api/admin/dsl/preview?source=PASTE', b'#' * 10485761, ctype='application/yaml', note='10MB+1')
    admin.raw('GET', '/api/admin/dsl/status')

    step('dsl.apply-generated')
    admin.raw('POST', '/api/admin/dsl/apply', {'previewId': '00000000-0000-4000-8000-000000000000'})
    st, ap = admin.raw('POST', '/api/admin/dsl/apply', {'previewId': gen_id.upper() if gen_id else ''})
    admin.raw('POST', '/api/admin/dsl/apply', {'previewId': gen_id})
    admin.raw('GET', '/api/admin/dsl/history')
    admin.raw('GET', '/api/admin/dsl/applied/download')
    admin.raw('GET', '/api/me/navigation')

    step('dsl.submit-custom')
    st, p1 = admin.raw('POST', '/api/admin/dsl/preview?source=UPLOAD', good, ctype='application/yaml')
    st, p2 = admin.raw('POST', '/api/admin/dsl/preview?source=PASTE', good, ctype='application/yaml')
    admin.raw('POST', '/api/admin/dsl/apply', {'previewId': p1.get('previewId')})
    admin.raw('GET', '/api/admin/dsl/preview')
    admin.raw('GET', '/api/admin/dsl/preview/download')
    admin.raw('DELETE', '/api/admin/dsl/preview')
    admin.raw('DELETE', '/api/admin/dsl/preview')
    admin.raw('POST', '/api/admin/dsl/apply', {'previewId': p2.get('previewId')})
    st, p3 = admin.raw('POST', '/api/admin/dsl/preview?source=PASTE', good, ctype='application/yaml')
    admin.raw('POST', '/api/admin/dsl/apply', {'previewId': p3.get('previewId'), 'extra': 1})
    st, hist = admin.raw('GET', '/api/admin/dsl/history')
    admin.raw('GET', '/api/admin/dsl/status')

    step('dsl.restore')
    if isinstance(hist, list) and len(hist) >= 2:
        old_rev = hist[-1]['revisionId']
        st, rp = admin.raw('POST', f'/api/admin/dsl/history/{old_rev}/restore')
        admin.raw('GET', '/api/admin/dsl/preview')
        admin.raw('DELETE', '/api/admin/dsl/preview')
        admin.raw('POST', f'/api/admin/dsl/history/{old_rev.upper()}/restore')
        admin.raw('DELETE', '/api/admin/dsl/preview')
        admin.raw('POST', f'/api/admin/dsl/history/{hist[0]["revisionId"]}/restore')
        admin.raw('GET', '/api/admin/dsl/status')
        admin.raw('DELETE', '/api/admin/dsl/preview')
    admin.raw('GET', '/api/admin/dsl/status')
    admin.raw('PUT', '/api/admin/dsl/status')

    # ---------------- invitations / registration ----------------
    step('inv.invite')
    admin.raw('POST', '/api/admin/invitations', {'email': '', 'language': 'fr'})
    admin.raw('POST', '/api/admin/invitations', {})
    admin.raw('POST', '/api/admin/invitations', {'email': 'user@example', 'language': 'JA'})
    admin.raw('POST', '/api/admin/invitations', {'email': 'user@example.com\n', 'language': 'ja'})
    admin.raw('POST', '/api/admin/invitations', {'email': 'a' * 243 + '@example.com', 'language': 'ja'})
    admin.raw('POST', '/api/admin/invitations', {'email': '   ', 'language': ''})
    admin.raw('POST', '/api/admin/invitations', {'email': 'admin@example.com', 'language': 'ja'})
    admin.raw('POST', '/api/admin/invitations', {'email': ' ADMIN@example.com ', 'language': 'en'})
    st, inv2 = admin.raw('POST', '/api/admin/invitations', {'email': ' User2@Example.COM ', 'language': 'en'})
    admin.raw('POST', '/api/admin/invitations', {'email': 'user2@example.com', 'language': 'ja'})
    st, inv3 = admin.raw('POST', '/api/admin/invitations', {'email': 'user3@example.com', 'language': 'ja'})
    st, inv4 = admin.raw('POST', '/api/admin/invitations', {'email': 'user4@example.com', 'language': 'ja'})
    tok2 = mail_token('user2@example.com')
    tok3 = mail_token('user3@example.com')
    tok4 = mail_token('user4@example.com')
    admin.raw('POST', '/api/admin/invitations', '{"email":')
    admin.raw('POST', '/api/admin/invitations', 'x', ctype='text/plain')

    step('inv.list')
    admin.raw('GET', '/api/admin/invitations')
    for p in ['1', '0001', '999999999', '0', '-1', 'a', '', '1234567890', '1.5']:
        admin.raw('GET', '/api/admin/invitations?page=' + p)

    step('inv.resend-cancel')
    i3 = inv3['invitationId'] if isinstance(inv3, dict) else 0
    i4 = inv4['invitationId'] if isinstance(inv4, dict) else 0
    admin.raw('POST', f'/api/admin/invitations/{i3}/resend')
    new_tok3 = mail_token('user3@example.com')
    anon.raw('POST', '/api/registration/verify', {'token': tok3}, origin=False)
    anon.raw('POST', '/api/registration/verify', {'token': new_tok3}, origin=False)
    admin.raw('POST', '/api/admin/invitations/999999/resend')
    admin.raw('POST', '/api/admin/invitations/abc/resend')
    admin.raw('POST', '/api/admin/invitations/0/resend')
    admin.raw('POST', f'/api/admin/invitations/{i4}/cancel')
    admin.raw('POST', f'/api/admin/invitations/{i4}/cancel')
    admin.raw('POST', f'/api/admin/invitations/{i4}/resend')
    admin.raw('POST', '/api/admin/invitations/abc/cancel')
    admin.raw('POST', '/api/admin/invitations/999999/cancel')
    admin.raw('GET', f'/api/admin/invitations/{i3}')
    admin.raw('DELETE', f'/api/admin/invitations/{i3}')

    step('reg.verify-complete')
    anon.raw('POST', '/api/registration/verify', {'token': tok2}, origin=False)
    anon.raw('POST', '/api/registration/verify', {'token': tok2}, origin=False)
    anon.raw('POST', '/api/registration/verify', {'token': tok4}, origin=False)
    anon.raw('POST', '/api/registration/verify', {'token': 'x' * 42}, origin=False)
    anon.raw('POST', '/api/registration/verify', {'token': 'A' * 43}, origin=False)
    anon.raw('POST', '/api/registration/verify', {}, origin=False)
    anon.raw('POST', '/api/registration/verify', '{"token":', origin=False)
    anon.raw('POST', '/api/registration/verify', {'token': tok2}, origin=False, headers={'Authorization': 'Bearer broken'})
    full = {'displayName': ' User Two ', 'password': 'user2-password-123', 'passwordConfirmation': 'user2-password-123',
            'language': 'en', 'theme': 'dark', 'fontSize': 'lg'}
    anon.raw('POST', '/api/registration/complete', {**full, 'token': tok2, 'password': 'short',
                                                    'passwordConfirmation': 'x', 'theme': 'auto'}, origin=False)
    anon.raw('POST', '/api/registration/complete', {'token': tok2}, origin=False)
    anon.raw('POST', '/api/registration/complete', {**full, 'token': 'A' * 43, 'displayName': ''}, origin=False)
    anon.raw('POST', '/api/registration/complete', {**full, 'token': 'A' * 43}, origin=False)
    anon.raw('POST', '/api/registration/complete', {**full, 'token': 'short'}, origin=False)
    anon.raw('POST', '/api/registration/complete', {**full, 'token': tok4}, origin=False)
    anon.raw('POST', '/api/registration/complete', {**full, 'token': tok3}, origin=False)
    anon.raw('POST', '/api/registration/complete', {**full, 'token': tok2, 'admin': True}, origin=False)
    anon.raw('POST', '/api/registration/complete', {**full, 'token': tok2}, origin=False)
    anon.raw('POST', '/api/registration/verify', {'token': tok2}, origin=False)
    anon.raw('POST', '/api/registration/complete', {**full, 'token': new_tok3, 'displayName': 'User Three',
                                                    'password': 'user3-password-123',
                                                    'passwordConfirmation': 'user3-password-123', 'language': 'ja',
                                                    'theme': 'light', 'fontSize': 'sm'}, origin=False)
    admin.raw('GET', '/api/admin/invitations')

    user2 = Session('user2')
    st, b = user2.raw('POST', '/api/auth/login', {'email': 'user2@example.com', 'password': 'user2-password-123'},
                      origin=False)
    user2.token = b.get('accessToken') if isinstance(b, dict) else None
    user3 = Session('user3')
    st, b = user3.raw('POST', '/api/auth/login', {'email': 'user3@example.com', 'password': 'user3-password-123'},
                      origin=False)
    user3.token = b.get('accessToken') if isinstance(b, dict) else None

    step('authz.non-admin')
    user2.raw('GET', '/api/admin/check')
    user2.raw('GET', '/api/admin/users')
    user2.raw('GET', '/api/admin/roles')
    user2.raw('POST', '/api/admin/roles', {'name': 'x'})
    user2.raw('GET', '/api/admin/dsl/status')
    user2.raw('POST', '/api/admin/dsl/preview?source=PASTE', b'#' * 10485761, ctype='application/yaml')
    user2.raw('GET', '/api/admin/no-such-api')
    user2.raw('GET', '/api/admin/role-transfer/export')
    user2.raw('GET', '/api/me/preferences')
    user2.raw('GET', '/api/me/work-role')
    user2.raw('GET', '/api/me/navigation')
    user2.raw('GET', '/api/me/permissions/schemas')
    user2.raw('GET', '/api/me/permissions/schemas?userId=1')
    user2.raw('GET', '/api/no-such-api')
    user2.raw('POST', '/api/tables/definition', {'schema': 'sample', 'table': 'dept'})
    user2.raw('POST', '/api/tables/rows/search', {'schema': 'sample', 'table': 'dept'})

    # ---------------- users admin ----------------
    step('users.list')
    admin.raw('GET', '/api/admin/users')
    for q in ['page=1&q=USER', 'page=1&q=%20%20', 'page=1&q=50%25', 'page=1&q=' + 'a' * 254, 'page=1&q=' + 'a' * 255,
              'page=0&q=' + 'a' * 255, 'page=2', 'page=x', 'q=two', 'q=%E3%80%80User%20Two%E3%80%80']:
        admin.raw('GET', '/api/admin/users?' + q)

    step('users.ops')
    admin.raw('PUT', '/api/admin/users/2/profile', {'displayName': '  新しい名前 ', 'language': 'en', 'admin': True})
    admin.raw('PUT', '/api/admin/users/2/profile', {'displayName': 'User Two', 'language': 'en'})
    admin.raw('PUT', '/api/admin/users/999/profile', {'displayName': 'x', 'language': 'en'})
    admin.raw('PUT', '/api/admin/users/999/profile', {'displayName': '', 'language': 'xx'})
    admin.raw('PUT', '/api/admin/users/0/profile', {'displayName': 'x', 'language': 'en'})
    admin.raw('PUT', '/api/admin/users/abc/profile', {'displayName': 'x', 'language': 'en'})
    admin.raw('PUT', '/api/admin/users/1/profile', {'displayName': '管理者', 'language': 'ja'})
    for op in ['grant-admin', 'revoke-admin', 'suspend', 'resume', 'reset-login-failures']:
        admin.raw('POST', f'/api/admin/users/1/{op}')
        admin.raw('POST', f'/api/admin/users/999/{op}')
        admin.raw('POST', f'/api/admin/users/abc/{op}')
        admin.raw('POST', f'/api/admin/users/-1/{op}')
    admin.raw('POST', '/api/admin/users/2/revoke-admin')
    admin.raw('POST', '/api/admin/users/2/resume')
    admin.raw('POST', '/api/admin/users/2/reset-login-failures')
    admin.raw('POST', '/api/admin/users/2/grant-admin')
    user2.raw('GET', '/api/admin/check')
    user2.raw('GET', '/api/admin/users?q=admin')
    user2.raw('POST', '/api/admin/users/2/revoke-admin')
    admin.raw('POST', '/api/admin/users/2/grant-admin')
    admin.raw('POST', '/api/admin/users/2/suspend')
    admin.raw('POST', '/api/admin/users/2/grant-admin')
    admin.raw('POST', '/api/admin/users/2/revoke-admin')
    user2.raw('GET', '/api/me/preferences')
    user2.raw('POST', '/api/auth/session/refresh')
    anon.raw('POST', '/api/auth/login', {'email': 'user2@example.com', 'password': 'user2-password-123'}, origin=False)
    admin.raw('GET', '/api/admin/users?q=user2')
    admin.raw('POST', '/api/admin/users/2/suspend')
    admin.raw('POST', '/api/admin/users/2/resume')
    admin.raw('POST', '/api/admin/users/2/revoke-admin')
    admin.raw('POST', '/api/admin/users/2/revoke-admin')
    st, b = user2.raw('POST', '/api/auth/login', {'email': 'user2@example.com', 'password': 'user2-password-123'},
                      origin=False)
    user2.token = b.get('accessToken') if isinstance(b, dict) else None
    user2.raw('GET', '/api/admin/check')

    step('users.lock')
    for i in range(5):
        anon.raw('POST', '/api/auth/login', {'email': 'user3@example.com', 'password': 'wrong-' + str(i)}, origin=False)
    anon.raw('POST', '/api/auth/login', {'email': 'user3@example.com', 'password': 'user3-password-123'}, origin=False)
    admin.raw('GET', '/api/admin/users?q=user3')
    admin.raw('POST', '/api/admin/users/3/reset-login-failures')
    admin.raw('POST', '/api/admin/users/3/reset-login-failures')
    st, b = user3.raw('POST', '/api/auth/login', {'email': 'user3@example.com', 'password': 'user3-password-123'},
                      origin=False)
    user3.token = b.get('accessToken') if isinstance(b, dict) else None
    admin.raw('GET', '/api/admin/users?q=user3')

    # ---------------- roles / groups ----------------
    step('roles.crud')
    admin.raw('GET', '/api/admin/roles')
    admin.raw('POST', '/api/admin/roles', {'name': ''})
    admin.raw('POST', '/api/admin/roles', {'name': '　'})
    admin.raw('POST', '/api/admin/roles', {'name': '​'})
    admin.raw('POST', '/api/admin/roles', {'name': '営業\n部'})
    admin.raw('POST', '/api/admin/roles', {'name': 'a' * 65})
    admin.raw('POST', '/api/admin/roles', {})
    admin.raw('POST', '/api/admin/roles', {'name': None})
    admin.raw('POST', '/api/admin/roles', {'name': 123})
    admin.raw('POST', '/api/admin/roles', '{"name":')
    admin.raw('POST', '/api/admin/roles', 'x', ctype='text/plain')
    admin.raw('PATCH', '/api/admin/roles')
    admin.raw('GET', '/api/admin/roles', headers={'Accept': 'image/png'})
    st, r_sales = admin.raw('POST', '/api/admin/roles', {'name': '  営業担当 ', 'roleId': 999, 'createdAt': '2000-01-01T00:00:00Z'})
    st, r_view = admin.raw('POST', '/api/admin/roles', {'name': '閲覧のみ'})
    st, r_tmp = admin.raw('POST', '/api/admin/roles', {'name': 'Sales'})
    admin.raw('POST', '/api/admin/roles', {'name': 'sales'})
    admin.raw('POST', '/api/admin/roles', {'name': 'Ｓａｌｅｓ'})
    admin.raw('POST', '/api/admin/roles', {'name': 'a' * 64})
    admin.raw('POST', '/api/admin/roles', {'name': 'a​b'})
    R1 = r_sales['roleId']
    R2 = r_view['roleId']
    R3 = r_tmp['roleId']
    admin.raw('GET', f'/api/admin/roles/{R1}')
    admin.raw('GET', '/api/admin/roles/0')
    admin.raw('GET', '/api/admin/roles/abc')
    admin.raw('GET', '/api/admin/roles/999')
    admin.raw('GET', '/api/admin/roles/99999999999999999999')
    admin.raw('PUT', f'/api/admin/roles/{R3}', {'name': 'SALES'})
    admin.raw('PUT', f'/api/admin/roles/{R3}', {'name': ' SALES '})
    admin.raw('PUT', f'/api/admin/roles/{R3}', {'name': '閲覧のみ'})
    admin.raw('PUT', f'/api/admin/roles/{R3}', {'name': ''})
    admin.raw('PUT', '/api/admin/roles/999', {'name': 'x'})
    admin.raw('PUT', '/api/admin/roles/999', {'name': ''})
    admin.raw('GET', '/api/admin/roles')
    for p in ['2', '3', '0', '-1', '1.5', '', 'a', '1234567890', '000000001']:
        admin.raw('GET', '/api/admin/roles?page=' + p)

    step('groups.crud')
    admin.raw('POST', '/api/admin/groups', {'name': ''})
    st, g1 = admin.raw('POST', '/api/admin/groups', {'name': '営業グループ'})
    st, g2 = admin.raw('POST', '/api/admin/groups', {'name': '空グループ'})
    admin.raw('POST', '/api/admin/groups', {'name': '営業グループ'})
    admin.raw('POST', '/api/admin/groups', {'name': '営業担当'})
    G1 = g1['groupId']
    G2 = g2['groupId']
    admin.raw('GET', '/api/admin/groups')
    admin.raw('GET', '/api/admin/groups?page=0')
    admin.raw('GET', f'/api/admin/groups/{G1}')
    admin.raw('GET', '/api/admin/groups/999')
    admin.raw('GET', '/api/admin/groups/abc')
    admin.raw('PUT', f'/api/admin/groups/{G2}', {'name': '空グループ'})
    admin.raw('PUT', f'/api/admin/groups/{G2}', {'name': '営業グループ'})
    admin.raw('PUT', f'/api/admin/groups/{G2}', {'name': '空のグループ'})
    admin.raw('PUT', '/api/admin/groups/999', {'name': 'x'})
    admin.raw('POST', f'/api/admin/groups/{G1}/members', {'userId': 2})
    admin.raw('POST', f'/api/admin/groups/{G1}/members', {'userId': 3})
    admin.raw('POST', f'/api/admin/groups/{G1}/members', {'userId': 2})
    admin.raw('POST', f'/api/admin/groups/{G1}/members', {'userId': 999})
    admin.raw('POST', f'/api/admin/groups/{G1}/members', {'userId': 0})
    admin.raw('POST', f'/api/admin/groups/{G1}/members', {})
    admin.raw('POST', f'/api/admin/groups/{G1}/members', {'userId': 'abc'})
    admin.raw('POST', f'/api/admin/groups/{G1}/members', {'userId': '2'})
    admin.raw('POST', f'/api/admin/groups/{G1}/members', {'userId': 2.5})
    admin.raw('POST', '/api/admin/groups/999/members', {'userId': 999})
    admin.raw('GET', f'/api/admin/groups/{G1}')
    admin.raw('DELETE', f'/api/admin/groups/{G1}/members/3')
    admin.raw('DELETE', f'/api/admin/groups/{G1}/members/3')
    admin.raw('DELETE', f'/api/admin/groups/{G1}/members/999')
    admin.raw('DELETE', f'/api/admin/groups/{G1}/members/0')
    admin.raw('DELETE', '/api/admin/groups/999/members/2')
    admin.raw('DELETE', f'/api/admin/groups/{G1}/members/abc')

    step('roles.assign')
    admin.raw('POST', f'/api/admin/roles/{R1}/assignments', {})
    admin.raw('POST', f'/api/admin/roles/{R1}/assignments', {'userId': 1, 'groupId': 2})
    admin.raw('POST', f'/api/admin/roles/{R1}/assignments', {'userId': None, 'groupId': None})
    admin.raw('POST', f'/api/admin/roles/{R1}/assignments', {'userId': 999})
    admin.raw('POST', f'/api/admin/roles/{R1}/assignments', {'groupId': 999})
    admin.raw('POST', f'/api/admin/roles/{R1}/assignments', {'userId': 'x'})
    admin.raw('POST', '/api/admin/roles/999/assignments', {'userId': 2})
    admin.raw('POST', f'/api/admin/roles/{R1}/assignments', {'groupId': G1})
    admin.raw('POST', f'/api/admin/roles/{R1}/assignments', {'groupId': G1})
    admin.raw('POST', f'/api/admin/roles/{R2}/assignments', {'userId': 2})
    admin.raw('POST', f'/api/admin/roles/{R1}/assignments', {'userId': 2})
    admin.raw('POST', f'/api/admin/roles/{R3}/assignments', {'userId': 3})
    admin.raw('GET', f'/api/admin/roles/{R1}/assignments')
    admin.raw('GET', '/api/admin/roles/999/assignments')
    admin.raw('GET', f'/api/admin/groups/{G1}/roles')
    admin.raw('GET', '/api/admin/groups/999/roles')
    admin.raw('GET', '/api/admin/users/2/roles')
    admin.raw('GET', '/api/admin/users/1/roles')
    admin.raw('GET', '/api/admin/users/999/roles')
    admin.raw('GET', '/api/admin/users/abc/roles')
    admin.raw('GET', '/api/admin/roles')
    admin.raw('GET', '/api/admin/groups')
    admin.raw('DELETE', f'/api/admin/roles/{R1}')
    admin.raw('DELETE', f'/api/admin/groups/{G1}')
    admin.raw('DELETE', '/api/admin/roles/999')
    admin.raw('DELETE', '/api/admin/groups/999')
    admin.raw('DELETE', f'/api/admin/roles/{R1}/assignments/users/1')
    admin.raw('DELETE', f'/api/admin/roles/{R1}/assignments/users/999')
    admin.raw('DELETE', f'/api/admin/roles/{R1}/assignments/groups/999')
    admin.raw('DELETE', '/api/admin/roles/999/assignments/groups/1')
    admin.raw('DELETE', f'/api/admin/roles/{R3}/assignments/users/3')
    admin.raw('DELETE', f'/api/admin/roles/{R3}/assignments/users/3')
    admin.raw('DELETE', f'/api/admin/groups/{G2}')
    admin.raw('GET', f'/api/admin/groups/{G2}')

    step('perm.tree')
    admin.raw('GET', f'/api/admin/roles/{R1}/permissions/schemas')
    admin.raw('GET', f'/api/admin/roles/{R1}/permissions/schemas', headers={'Accept-Language': 'en-US'})
    admin.raw('GET', f'/api/admin/roles/{R1}/permissions/tables?schema=sample')
    admin.raw('GET', f'/api/admin/roles/{R1}/permissions/tables')
    admin.raw('GET', f'/api/admin/roles/{R1}/permissions/tables?schema=')
    admin.raw('GET', f'/api/admin/roles/{R1}/permissions/tables?schema=X')
    admin.raw('GET', f'/api/admin/roles/{R1}/permissions/columns?schema=sample&table=emp')
    admin.raw('GET', f'/api/admin/roles/{R1}/permissions/columns?schema=sample')
    admin.raw('GET', f'/api/admin/roles/{R1}/permissions/columns?table=emp')
    admin.raw('GET', '/api/admin/roles/999/permissions/schemas')
    admin.raw('GET', '/api/admin/roles/999/permissions/tables')

    step('perm.save')
    P = f'/api/admin/roles/{R1}/permissions'
    admin.raw('PUT', P, {'entries': [{'schemaName': 'sample', 'main': 'READ'}]})
    admin.raw('PUT', P, {'scope': {'schemaName': 'sample', 'tableName': 'emp', 'columnName': 'id'}, 'entries': []})
    admin.raw('PUT', P, {'scope': {'schemaName': ''}, 'entries': []})
    admin.raw('PUT', P, {'scope': {'schemaName': 'sample', 'tableName': ''}, 'entries': []})
    admin.raw('PUT', P, {'scope': {'schemaName': 'a' * 129}, 'entries': []})
    admin.raw('PUT', P, {'scope': {'schemaName': 'sample'}})
    admin.raw('PUT', P, {'scope': {'schemaName': 'sample'}, 'entries': []})
    admin.raw('PUT', P, {'scope': {'schemaName': 'sample'}, 'entries': [None]})
    admin.raw('PUT', P, {'scope': {'schemaName': 'sample'}, 'entries': [{'schemaName': 'sample', 'main': 'read'}]})
    admin.raw('PUT', P, {'scope': {'schemaName': 'sample'}, 'entries': [{'schemaName': 'sample', 'tableName': 'emp', 'main': 'READ'}]})
    admin.raw('PUT', P, {'scope': {'schemaName': 'sample', 'tableName': 'emp'},
                         'entries': [{'schemaName': 'sample', 'tableName': 'emp', 'columnName': 'id', 'main': 'READ', 'create': True}]})
    admin.raw('PUT', P, {'scope': {'schemaName': 'sample', 'tableName': 'emp'},
                         'entries': [{'schemaName': 'sample', 'tableName': 'emp', 'main': 'READ'},
                                     {'schemaName': 'sample', 'tableName': 'emp', 'main': 'FULL'}]})
    admin.raw('PUT', P, {'scope': {'schemaName': 'sample', 'tableName': 'emp'},
                         'entries': [{'schemaName': 'sample', 'tableName': 'emp2', 'columnName': 'c', 'main': 'READ'}]})
    admin.raw('PUT', P, {'scope': {'schemaName': 'sample', 'tableName': 'emp'},
                         'entries': [{'schemaName': 'sample', 'tableName': 'emp', 'columnName': 'name', 'main': 'NONE'},
                                     {'schemaName': 'sample', 'tableName': 'emp', 'columnName': 'nosuch', 'main': 'READ'}]})
    admin.raw('PUT', P, {'scope': {'schemaName': 'sample'}, 'entries': [{'schemaName': 'sample', 'main': 'FULL', 'create': 'yes'}]})
    admin.raw('PUT', '/api/admin/roles/999/permissions', {'scope': {'schemaName': 'sample'},
                                                          'entries': [{'schemaName': 'sample', 'main': 'READ'}]})
    admin.raw('PUT', P, {'scope': {'schemaName': 'sample'},
                         'entries': [{'schemaName': 'sample', 'main': 'FULL', 'create': True, 'delete': True}]})
    admin.raw('PUT', P, {'scope': {'schemaName': 'sample'},
                         'entries': [{'schemaName': 'sample', 'main': 'FULL', 'create': True, 'delete': True}]})
    admin.raw('PUT', P, {'scope': {'schemaName': 'sample', 'tableName': 'emp'},
                         'entries': [{'schemaName': 'sample', 'tableName': 'emp', 'columnName': 'joined_at', 'main': 'NONE'},
                                     {'schemaName': 'sample', 'tableName': 'emp', 'columnName': None, 'main': None,
                                      'create': None, 'delete': None}]})
    admin.raw('PUT', P, {'scope': {'schemaName': 'nosch'}, 'entries': [{'schemaName': 'nosch', 'main': 'READ'}]})
    admin.raw('PUT', P, {'scope': {'schemaName': 'nosch'}, 'entries': [{'schemaName': 'nosch'}]})
    admin.raw('PUT', f'/api/admin/roles/{R2}/permissions', {'scope': {'schemaName': 'sample'},
                                                            'entries': [{'schemaName': 'sample', 'main': 'READ'}]})
    admin.raw('PUT', f'/api/admin/roles/{R2}/permissions', {'scope': {'schemaName': 'sample', 'tableName': 'ghost'},
                                                            'entries': [{'schemaName': 'sample', 'tableName': 'ghost', 'main': 'NONE'}]})
    admin.raw('GET', f'{P}/schemas')
    admin.raw('GET', f'{P}/tables?schema=sample')
    admin.raw('GET', f'{P}/columns?schema=sample&table=emp')
    admin.raw('POST', f'{P}/clear', {})
    admin.raw('POST', f'{P}/clear', {'targets': []})
    admin.raw('POST', f'{P}/clear', {'targets': [None]})
    admin.raw('POST', f'{P}/clear', {'targets': [{'schemaName': 'sample'}]})
    admin.raw('POST', f'{P}/clear', {'targets': [{'schemaName': 'old'}, {'schemaName': 'old'}]})
    admin.raw('POST', f'{P}/clear', {'targets': [{'schemaName': 'old'}, {'schemaName': 'old2'}]})
    admin.raw('POST', '/api/admin/roles/999/permissions/clear', {'targets': [{'schemaName': 'old'}]})

    step('me.as-user2')
    user2.raw('GET', '/api/me/work-role')
    user2.raw('GET', '/api/me/navigation')
    user2.raw('GET', '/api/me/navigation', headers={'Accept-Language': 'en'})
    user2.raw('GET', '/api/me/permissions/schemas')
    user2.raw('GET', '/api/me/permissions/tables?schema=sample')
    user2.raw('GET', '/api/me/permissions/columns?schema=sample&table=emp')
    user2.raw('GET', '/api/me/permissions/tables?schema=' + 'x' * 200)
    user2.raw('PUT', '/api/me/work-role', {'roleId': R3})
    user2.raw('PUT', '/api/me/work-role', {'roleId': 0})
    user2.raw('PUT', '/api/me/work-role', {'roleId': R2, 'userId': 3})
    user2.raw('GET', '/api/me/work-role')
    user2.raw('PUT', '/api/me/work-role', {'roleId': R2})
    user2.raw('GET', '/api/me/navigation')
    user2.raw('PUT', '/api/me/work-role', {'roleId': R1})
    user3.raw('GET', '/api/me/work-role')
    user3.raw('GET', '/api/me/navigation')
    user3.raw('GET', '/api/me/permissions/schemas')

    # ---------------- business data ----------------
    step('biz.definition')
    st, d = user2.raw('POST', '/api/tables/definition', {'schema': 'sample', 'table': 'dept'})
    DEF = d.get('definitionId') if isinstance(d, dict) else None
    user2.raw('POST', '/api/tables/definition', {'schema': 'sample', 'table': 'emp', 'purpose': 'VIEW'})
    user2.raw('POST', '/api/tables/definition', {'schema': 'sample', 'table': 'emp', 'purpose': 'CREATE'})
    user2.raw('POST', '/api/tables/definition', {'schema': 'sample', 'table': 'emp', 'purpose': 'UPDATE'})
    user2.raw('POST', '/api/tables/definition', {'schema': 'sample', 'table': 'dept', 'purpose': 'view'})
    user2.raw('POST', '/api/tables/definition', {'schema': 'sample', 'table': 'dept', 'purpose': 'EDIT'})
    user2.raw('POST', '/api/tables/definition', {'schema': 'sample', 'table': 'nosuch'})
    user2.raw('POST', '/api/tables/definition', {'schema': 'nosuch', 'table': 'dept'})
    user2.raw('POST', '/api/tables/definition', {})
    user2.raw('POST', '/api/tables/definition', {'schema': 'sample', 'table': 'ghost'})
    user2.raw('POST', '/api/tables/definition', {'schema': 'sample', 'table': 'dept',
                                                 'definitionId': {'dslHash': 'x', 'workRoleId': 999}})
    user2.raw('POST', '/api/tables/definition', {'schema': 'sample', 'table': 'dept', 'definitionId': DEF})
    user2.raw('POST', '/api/tables/definition', '{"schema":')
    user2.raw('POST', '/api/tables/definition', 'x', ctype='text/plain')
    user3.raw('POST', '/api/tables/definition', {'schema': 'sample', 'table': 'dept'})
    user2.raw('GET', '/api/tables/definition')

    step('biz.search')
    S = '/api/tables/rows/search'
    base = {'schema': 'sample', 'table': 'emp'}
    user2.raw('POST', S, {'schema': 'sample', 'table': 'dept'})
    user2.raw('POST', S, base)
    user2.raw('POST', S, {**base, 'conditions': [{'column': 'name', 'value': '山田'}]})
    user2.raw('POST', S, {**base, 'conditions': [{'column': 'name', 'value': '%'}]})
    user2.raw('POST', S, {**base, 'conditions': [{'column': 'id', 'value': '1'}]})
    user2.raw('POST', S, {**base, 'conditions': [{'column': 'id', 'value': '1a'}]})
    user2.raw('POST', S, {**base, 'conditions': [{'column': 'id', 'value': ''}]})
    user2.raw('POST', S, {**base, 'conditions': [{'column': 'dept_code', 'value': 'D1'}]})
    user2.raw('POST', S, {**base, 'conditions': [{'column': 'dept_code', 'values': ['D1']}]})
    user2.raw('POST', S, {**base, 'conditions': [{'column': 'active', 'values': ['true']}]})
    user2.raw('POST', S, {**base, 'conditions': [{'column': 'active', 'values': ['', 'false']}]})
    user2.raw('POST', S, {**base, 'conditions': [{'column': 'active', 'values': ['X']}]})
    user2.raw('POST', S, {**base, 'conditions': [{'column': 'active', 'value': 'true'}]})
    user2.raw('POST', S, {**base, 'conditions': [{'column': 'joined_at', 'from': '2000-01-01T00:00:00Z'}]})
    user2.raw('POST', S, {'schema': 'sample', 'table': 'dept', 'conditions': [{'column': 'code', 'value': 'D1'}]})
    user2.raw('POST', S, {'schema': 'sample', 'table': 'dept', 'conditions': [{'column': 'name', 'value': '部'}]})
    user2.raw('POST', S, {**base, 'conditions': [{'column': 'id', 'from': '1', 'to': '1'}]})
    user2.raw('POST', S, {**base, 'conditions': [{'column': 'nosuch', 'value': 'x'}]})
    user2.raw('POST', S, {**base, 'conditions': [{'column': 'name', 'value': 'a'}, {'column': 'name', 'value': 'b'}]})
    user2.raw('POST', S, {**base, 'conditions': [None, {'column': None, 'value': 'x'}]})
    user2.raw('POST', S, {**base, 'conditions': [{'column': 'name', 'value': 'x' * 1001}]})
    user2.raw('POST', S, {**base, 'conditions': [{'column': 'name', 'value': 'x' * 1000}]})
    user2.raw('POST', S, {**base, 'conditions': [{'column': 'joined_at', 'value': 'x'}]})
    user2.raw('POST', S, {**base, 'sort': {'column': 'name', 'direction': 'DESC'}})
    user2.raw('POST', S, {**base, 'sort': {'column': 'name', 'direction': 'desc'}})
    user2.raw('POST', S, {**base, 'sort': {'column': 'nosuch'}})
    user2.raw('POST', S, {**base, 'sort': {'column': 'joined_at'}})
    user2.raw('POST', S, {**base, 'sort': {'column': 'dept_code'}})
    for pg, sz in [(2, 20), (0, 20), (1000001, 20), (1.5, 20), (2.0, 50.0), (1, 10), (1, 101), ('1', 20), (1000000, 100)]:
        user2.raw('POST', S, {**base, 'page': pg, 'size': sz})
    user2.raw('POST', S, {**base, 'page': 0, 'conditions': [{'column': 'id', 'value': 'x'}]})
    user2.raw('POST', S, {'schema': 'sample', 'table': 'ghost'})
    user2.raw('POST', S, {**base, 'definitionId': DEF})
    user2.raw('POST', S, b'{"schema":"sample","table":"emp","pad":"' + b'x' * 65537 + b'"}')
    pre = b'{"schema":"sample","table":"emp","pad":"'
    user2.raw('POST', S, pre + b'x' * (65536 - len(pre) - 2) + b'"}', note='exactly 65536')
    anon.raw('POST', S, b'{"pad":"' + b'x' * 65537 + b'"}', origin=False)

    step('biz.detail')
    G = '/api/tables/rows/get'
    user2.raw('POST', G, {**base, 'key': {'id': '1'}})
    user2.raw('POST', G, {**base, 'key': {'id': 'x'}})
    user2.raw('POST', G, {**base, 'key': {'id': '999'}})
    user2.raw('POST', G, {**base, 'key': {}})
    user2.raw('POST', G, {**base, 'key': {'id': '1', 'name': 'x'}})
    user2.raw('POST', G, {**base, 'key': {'id': None}})
    user2.raw('POST', G, {**base})
    user2.raw('POST', G, {'schema': 'sample', 'table': 'dept', 'key': {'code': 'D1'}})
    user2.raw('POST', G, {'schema': 'sample', 'table': 'ghost', 'key': {'gid': '1'}})

    step('biz.reference')
    R = '/api/tables/reference/rows'
    rb = {'schema': 'sample', 'table': 'emp', 'column': 'dept_code'}
    user2.raw('POST', R, {**rb, 'conditions': [{'column': 'name', 'value': '部'}], 'page': 1})
    user2.raw('POST', R, {**rb, 'conditions': [{'column': 'code', 'value': 'D1'}], 'page': 1})
    user2.raw('POST', R, {**rb, 'conditions': [{'column': 'name', 'value': '%'}], 'page': 1})
    user2.raw('POST', R, {**rb, 'value': 'D1'})
    user2.raw('POST', R, {**rb, 'value': 'D9'})
    user2.raw('POST', R, {**rb, 'value': 'D1', 'conditions': [{'column': 'name', 'value': 'x'}]})
    user2.raw('POST', R, {**rb})
    user2.raw('POST', R, {**rb, 'conditions': [{'column': 'name', 'value': 'x'}], 'page': 0})
    user2.raw('POST', R, {**rb, 'conditions': [{'column': 'name', 'value': 'x'}]})
    user2.raw('POST', R, {**rb, 'conditions': [{'column': 'name', 'value': ''}], 'page': 1})
    user2.raw('POST', R, {**rb, 'conditions': [{'column': 'nosuch', 'value': 'x'}], 'page': 1})
    user2.raw('POST', R, {**rb, 'conditions': [{'column': 'name', 'value': 'a'}, {'column': 'name', 'value': 'b'}], 'page': 1})
    user2.raw('POST', R, {'schema': 'sample', 'table': 'emp', 'value': 'D1'})
    user2.raw('POST', R, {'schema': 'sample', 'table': 'emp', 'column': 'name', 'value': 'D1'})
    user2.raw('POST', R, {**rb, 'value': 'x' * 1001})

    step('biz.write')
    W = '/api/tables/rows'
    dept = {'schema': 'sample', 'table': 'dept'}
    st, d = user2.raw('POST', '/api/tables/definition', {**dept, 'purpose': 'CREATE'})
    DEF = d.get('definitionId') if isinstance(d, dict) else None
    st, d = user2.raw('POST', '/api/tables/definition', {**base, 'purpose': 'CREATE'})
    DEFE = d.get('definitionId') if isinstance(d, dict) else None
    user2.raw('POST', W, {**dept, 'values': {'code': 'D3', 'name': '総務部'}})
    user2.raw('POST', W, {**dept, 'definitionId': {'dslHash': 'x', 'workRoleId': None}, 'values': {'code': 'D3', 'name': '総務部'}})
    user2.raw('POST', W, {**dept, 'definitionId': DEF, 'values': {'code': 'D3', 'name': '総務部'}})
    user2.raw('POST', W, {**dept, 'definitionId': DEF, 'values': {'code': 'D1', 'name': '重複'}})
    user2.raw('POST', W, {**dept, 'definitionId': DEF, 'values': {'code': 'd4', 'name': ''}})
    user2.raw('POST', W, {**dept, 'definitionId': DEF, 'values': {'code': 'ABCDEFGHIJK', 'nosuch': 'x'}})
    user2.raw('POST', W, {**dept, 'definitionId': DEF, 'values': {'code': None, 'name': None}})
    user2.raw('POST', W, {**dept, 'definitionId': DEF, 'values': {}})
    user2.raw('POST', W, {**base, 'definitionId': DEFE, 'values': {'name': '新人', 'dept_code': 'D9', 'active': 'true'}})
    user2.raw('POST', W, {**base, 'definitionId': DEFE, 'values': {'name': '新人', 'dept_code': 'D1', 'active': 'TRUE'}})
    user2.raw('POST', W, {**base, 'definitionId': DEFE, 'values': {'name': '新人', 'id': '0', 'active': 'true'}})
    user2.raw('POST', W, {**base, 'definitionId': DEFE, 'values': {'name': '新人', 'id': '100000', 'active': 'true'}})
    user2.raw('POST', W, {**base, 'definitionId': DEFE, 'values': {'name': '新人', 'id': '99999999999', 'active': 'true'}})
    user2.raw('POST', W, {**base, 'definitionId': DEFE, 'values': {'name': '新人', 'joined_at': '2026-01-01T09:00:00+09:00', 'active': 'true'}})
    user2.raw('POST', W, {**base, 'definitionId': DEFE, 'values': {'name': '新人', 'dept_code': 'D1', 'active': 'true'}})
    user2.raw('POST', W, {**base, 'definitionId': DEFE, 'values': {'name': '新人2', 'id': '10', 'dept_code': 'D2', 'active': 'false'}})
    user2.raw('POST', G, {**base, 'key': {'id': '10'}})
    user2.raw('PATCH', W, {**base, 'definitionId': DEFE, 'key': {'id': '10'}, 'values': {'name': '改名'}})
    user2.raw('PATCH', W, {**base, 'definitionId': DEFE, 'key': {'id': '10'}, 'values': {}})
    user2.raw('PATCH', W, {**base, 'definitionId': DEFE, 'key': {'id': '10'}, 'values': {'id': '11'}})
    user2.raw('PATCH', W, {**base, 'definitionId': DEFE, 'key': {'id': '999'}, 'values': {'name': 'x'}})
    user2.raw('PATCH', W, {**base, 'definitionId': DEFE, 'key': {'id': '10'}, 'values': {'name': None}})
    user2.raw('PATCH', W, {**base, 'definitionId': DEFE, 'key': {'id': '10'}, 'values': {'dept_code': 'D9'}})
    user2.raw('PATCH', W, {**base, 'definitionId': DEFE, 'key': {'id': '10'}, 'values': {'dept_code': 'D3'}})
    user2.raw('PATCH', W, {**base, 'definitionId': DEFE, 'key': {}, 'values': {'name': 'x'}})
    user2.raw('POST', G, {**base, 'key': {'id': '10'}})
    user2.raw('POST', W + '/delete', {**dept, 'definitionId': DEF, 'key': {'code': 'D1'}})
    user2.raw('POST', W + '/delete', {**dept, 'definitionId': DEF, 'key': {'code': 'D3'}})
    user2.raw('POST', W + '/delete', {**base, 'definitionId': DEFE, 'key': {'id': '10'}})
    user2.raw('POST', W + '/delete', {**base, 'definitionId': DEFE, 'key': {'id': '10'}})
    user2.raw('POST', W + '/delete', {**base, 'key': {'id': '3'}})
    user2.raw('POST', W + '/delete', {'schema': 'sample', 'table': 'ghost', 'definitionId': DEFE, 'key': {'gid': '1'}})
    user2.raw('PUT', W, {**base})
    user2.raw('POST', S, {**base})
    # 読み取りだけのロール
    user2.raw('PUT', '/api/me/work-role', {'roleId': R2})
    st, d = user2.raw('POST', '/api/tables/definition', {**dept, 'purpose': 'CREATE'})
    DEF2 = d.get('definitionId') if isinstance(d, dict) else None
    user2.raw('POST', W, {**dept, 'definitionId': DEF2, 'values': {'code': 'D5', 'name': 'x'}})
    user2.raw('POST', W, {**dept, 'definitionId': DEF, 'values': {'code': 'D5', 'name': 'x'}})
    user2.raw('POST', W + '/delete', {**dept, 'definitionId': DEF2, 'key': {'code': 'D1'}})
    user2.raw('PATCH', W, {**dept, 'definitionId': DEF2, 'key': {'code': 'D1'}, 'values': {'name': 'x'}})
    user2.raw('POST', R, {**rb, 'value': 'D1'})
    user2.raw('POST', '/api/tables/definition', {'schema': 'sample', 'table': 'ghost'})
    user2.raw('POST', S, {'schema': 'sample', 'table': 'ghost'})
    user2.raw('PUT', '/api/me/work-role', {'roleId': R1})

    # ---------------- role transfer ----------------
    step('rt.export')
    st, exp = admin.raw('GET', '/api/admin/role-transfer/export')
    exp_text = exp if isinstance(exp, str) else ''
    RT = '/api/admin/role-transfer'
    step('rt.check')
    admin.raw('POST', RT + '/check', exp_text, ctype='application/yaml')
    admin.raw('POST', RT + '/check', exp_text, ctype='application/json')
    admin.raw('POST', RT + '/check', 'version: 2\nroles: {}\n', ctype='application/yaml')
    admin.raw('POST', RT + '/check', 'version: 1\n', ctype='application/yaml')
    admin.raw('POST', RT + '/check', 'version: 1\nroles: [\n', ctype='application/yaml')
    admin.raw('POST', RT + '/check', 'version: 1\nroles:\n  R:\n    schemas:\n      S:\n        main: read\n', ctype='application/yaml')
    admin.raw('POST', RT + '/check', 'version: 1\nroles:\n  R:\n    schemas:\n      S:\n        tables:\n          T:\n            columns:\n              C: {create: true}\n', ctype='application/yaml')
    admin.raw('POST', RT + '/check', 'version: 1\nroles:\n  Sales: {}\n  sales: {}\n', ctype='application/yaml')
    admin.raw('POST', RT + '/check', 'version: 1\nroles: !!binary aGVsbG8=\n', ctype='application/yaml')
    admin.raw('POST', RT + '/check', 'version: 1\nversion: 1\nroles: {}\n', ctype='application/yaml')
    admin.raw('POST', RT + '/check', 'version: 1\nroles: {}\nfoo: 1\n', ctype='application/yaml')
    admin.raw('POST', RT + '/check', 'version: 1\nroles:\n  R:\n    x: ' + '[' * 10 + ']' * 10 + '\n', ctype='application/yaml')
    admin.raw('POST', RT + '/check', 'version: 1\nroles:\n  A: &a {}\n  B: *a\n', ctype='application/yaml')
    admin.raw('POST', RT + '/check', 'version: 1\nroles:\n  "": {}\n  "a\\nb": {}\n  X:\n    schemas:\n      "": {main: READ}\n', ctype='application/yaml')
    admin.raw('POST', RT + '/check', 'version: 1\nroles:\n  R:\n    schemas:\n      S:\n        create: "true"\n        delete: yes\n', ctype='application/yaml')
    admin.raw('POST', RT + '/check', 'x' * 100, ctype='application/yaml')
    admin.raw('POST', RT + '/check', '', ctype='application/yaml')
    newy = ('version: 1\nroles:\n  営業担当:\n    schemas:\n      sample:\n        main: READ\n'
            '  " 新規 ":\n    schemas:\n      sample:\n        main: READ\n        tables:\n          emp:\n'
            '            main: FULL\n            delete: true\n            columns:\n              name: NONE\n'
            '      OLD:\n        main: READ\n')
    st, ck = admin.raw('POST', RT + '/check', newy, ctype='application/yaml')
    fp = ck.get('fingerprint') if isinstance(ck, dict) else None
    step('rt.apply')
    admin.raw('POST', RT + '/apply', newy, ctype='application/yaml')
    admin.raw('POST', RT + '/apply', newy, ctype='application/yaml', headers={'X-Role-Transfer-Fingerprint': ''})
    admin.raw('POST', RT + '/apply', newy, ctype='application/yaml', headers={'X-Role-Transfer-Fingerprint': (fp or 'a' * 64).upper()})
    admin.raw('POST', RT + '/apply', newy, ctype='application/yaml', headers={'X-Role-Transfer-Fingerprint': 'xyz'})
    admin.raw('POST', RT + '/apply', newy, ctype='application/yaml', headers={'X-Role-Transfer-Fingerprint': '0' * 64})
    admin.raw('POST', RT + '/apply', 'version: 2\nroles: {}\n', ctype='application/yaml', headers={'X-Role-Transfer-Fingerprint': '0' * 64})
    admin.raw('POST', RT + '/apply', newy, ctype='text/plain', headers={'X-Role-Transfer-Fingerprint': fp or ''})
    admin.raw('POST', RT + '/apply', newy, ctype='application/yaml', headers={'X-Role-Transfer-Fingerprint': fp or ''})
    admin.raw('POST', RT + '/apply', newy, ctype='application/yaml', headers={'X-Role-Transfer-Fingerprint': fp or ''})
    st, ck2 = admin.raw('POST', RT + '/check', newy, ctype='application/yaml')
    fp2 = ck2.get('fingerprint') if isinstance(ck2, dict) else ''
    admin.raw('POST', RT + '/apply', newy, ctype='application/yaml', headers={'X-Role-Transfer-Fingerprint': fp2})
    admin.raw('GET', '/api/admin/roles')
    admin.raw('GET', RT + '/export')
    admin.raw('POST', RT + '/check', b'version: 1\nroles: {}\n#' + b'x' * 5242880, ctype='application/yaml')
    admin.raw('POST', RT + '/check', ('version: 1\nroles: {}\n# ' + 'x' * 65537 + '\n'), ctype='application/yaml')

    # ---------------- 後片付けの系（削除・DSL の再適用の影響） ----------------
    step('roles.delete')
    admin.raw('DELETE', f'/api/admin/roles/{R3}')
    admin.raw('DELETE', f'/api/admin/roles/{R3}')
    admin.raw('GET', '/api/admin/roles')
    step('dsl.reapply-generated')
    st, hist = admin.raw('GET', '/api/admin/dsl/history')
    if isinstance(hist, list) and hist:
        st, rp = admin.raw('POST', f'/api/admin/dsl/history/{hist[-1]["revisionId"]}/restore')
        admin.raw('POST', '/api/admin/dsl/apply', {'previewId': rp.get('previewId') if isinstance(rp, dict) else ''})
    admin.raw('GET', f'/api/admin/roles/{R1}/permissions/tables?schema=sample')
    admin.raw('POST', f'/api/admin/roles/{R2}/permissions/clear', {'targets': [{'schemaName': 'sample', 'tableName': 'ghost'}]})
    admin.raw('GET', f'/api/admin/roles/{R2}/permissions/tables?schema=sample')
    user2.raw('POST', '/api/tables/rows/search', {**base, 'definitionId': DEFE})
    user2.raw('POST', W, {**dept, 'definitionId': DEF, 'values': {'code': 'D6', 'name': 'x'}})
    user2.raw('GET', '/api/me/navigation')
    admin.raw('GET', '/api/admin/dsl/history')

    step('logout')
    admin.raw('POST', '/api/auth/session/logout')
    admin.raw('POST', '/api/auth/session/refresh')
    admin.raw('GET', '/api/admin/check')

    json.dump(records, open(OUT, 'w'), ensure_ascii=False, indent=1)
    print('records', len(records))


if __name__ == '__main__':
    try:
        main()
    finally:
        json.dump(records, open(OUT, 'w'), ensure_ascii=False, indent=1)
