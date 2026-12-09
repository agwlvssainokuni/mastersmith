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
import json, sys, urllib.request, http.cookiejar
sys.path.insert(0, sys.argv[1])
from client import Client
before = json.load(open(sys.argv[2]))
# (AC-IDB-039-2) 元のアプリが発行したリフレッシュトークンで更新
old = Client()
for name, value, path in before['refreshCookies']:
    old.jar.set_cookie(http.cookiejar.Cookie(0, name, value, None, False, 'localhost.local', False, False, path, True,
        False, None, False, None, None, {}))
    old.jar.set_cookie(http.cookiejar.Cookie(0, name, value, None, False, 'localhost', False, False, path, True,
        False, None, False, None, None, {}))
st, b = old.call('POST', '/api/auth/session/refresh')
print('refresh with original token:', st, b and b.get('user', {}).get('email'))
admin = Client(); admin.login('admin@example.com', 'admin-password-123')
user = Client(); user.login('user2@example.com', 'user2-password-123')
print('admin area:', admin.call('GET', '/api/admin/users?page=1')[0])
ok = True
for p, (st, body) in before['user'].items():
    now = user.call('GET', p)
    same = now[0] == st and now[1] == body
    ok &= same
    print('same' if same else 'DIFF', p, '' if same else (json.dumps(body, ensure_ascii=False)[:300], json.dumps(now[1], ensure_ascii=False)[:300]))
for key, path in [('adminRoles', '/api/admin/roles?page=1'), ('dslStatus', '/api/admin/dsl/status'), ('history', '/api/admin/dsl/history')]:
    now = admin.call('GET', path)
    same = now[1] == before[key][1]
    ok &= same
    print('same' if same else 'DIFF', path, '' if same else (json.dumps(before[key][1], ensure_ascii=False)[:400], json.dumps(now[1], ensure_ascii=False)[:400]))
print('ALL SAME' if ok else 'SOME DIFF')
