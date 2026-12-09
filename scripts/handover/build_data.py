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
import json, re, sys, time, urllib.request
sys.path.insert(0, sys.argv[1])
from client import Client
yaml = open(sys.argv[2]).read()
out = {}
admin = Client(); admin.login('admin@example.com', 'admin-password-123')
st, prev = admin.call('POST', '/api/admin/dsl/preview?source=PASTE', yaml, 'application/yaml'); assert st in (200, 201), (st, prev)
st, ap = admin.call('POST', '/api/admin/dsl/apply', {'previewId': prev['previewId']}); assert st == 200, (st, ap)
# 適用の後にもう1つプレビューを置く（プレビューと適用の履歴の両方を残す）
st, prev2 = admin.call('POST', '/api/admin/dsl/preview?source=PASTE', yaml + '\n', 'application/yaml'); assert st in (200, 201), (st, prev2)
st, inv = admin.call('POST', '/api/admin/invitations', {'email': 'user2@example.com', 'language': 'en'}); assert st == 201, (st, inv)
time.sleep(1)
msgs = json.load(urllib.request.urlopen('http://localhost:8025/api/v1/messages'))['messages']
mid = msgs[0]['ID']
text = json.load(urllib.request.urlopen(f'http://localhost:8025/api/v1/message/{mid}'))['Text']
token = re.search(r'#token=([A-Za-z0-9_\-%.~]+)', text).group(1)
anon = Client()
st, b = anon.call('POST', '/api/registration/complete', {'token': urllib.request.unquote(token), 'displayName': 'User Two',
    'password': 'user2-password-123', 'passwordConfirmation': 'user2-password-123', 'language': 'en', 'theme': 'dark', 'fontSize': 'lg'})
assert st == 204, (st, b)
st, g = admin.call('POST', '/api/admin/groups', {'name': '営業グループ'}); assert st == 201, (st, g)
st, r1 = admin.call('POST', '/api/admin/roles', {'name': '営業担当'}); assert st == 201
st, r2 = admin.call('POST', '/api/admin/roles', {'name': '閲覧のみ'}); assert st == 201
st, b = admin.call('PUT', f"/api/admin/roles/{r1['roleId']}/permissions", {'scope': {'schemaName': 'sales'}, 'entries': [
    {'schemaName': 'sales', 'main': 'FULL', 'create': True, 'delete': False}]}); assert st == 204, (st, b)
st, b = admin.call('PUT', f"/api/admin/roles/{r1['roleId']}/permissions", {'scope': {'schemaName': 'sales', 'tableName': 'emp_mst'}, 'entries': [
    {'schemaName': 'sales', 'tableName': 'emp_mst', 'main': 'READ', 'create': False, 'delete': None},
    {'schemaName': 'sales', 'tableName': 'emp_mst', 'columnName': 'boss_dept', 'main': 'NONE'}]}); assert st == 204, (st, b)
st, b = admin.call('PUT', f"/api/admin/roles/{r2['roleId']}/permissions", {'scope': {'schemaName': 'sales'}, 'entries': [
    {'schemaName': 'sales', 'main': 'READ'}]}); assert st == 204, (st, b)
st, users = admin.call('GET', '/api/admin/users?page=1&q=user2')
uid = users['items'][0]['userId']
assert admin.call('POST', f"/api/admin/groups/{g['groupId']}/members", {'userId': uid})[0] == 204
assert admin.call('POST', f"/api/admin/roles/{r1['roleId']}/assignments", {'groupId': g['groupId']})[0] == 204
assert admin.call('POST', f"/api/admin/roles/{r2['roleId']}/assignments", {'userId': uid})[0] == 204
user = Client(); user.login('user2@example.com', 'user2-password-123')
assert user.call('PUT', '/api/me/work-role', {'roleId': r1['roleId']})[0] == 204
def snapshot(c):
    s = {}
    for p in ['/api/me/work-role', '/api/me/navigation', '/api/me/permissions/schemas',
              '/api/me/permissions/tables?schema=sales', '/api/me/permissions/columns?schema=sales&table=emp_mst',
              '/api/me/preferences']:
        s[p] = c.call('GET', p)
    return s
out['user'] = snapshot(user)
out['adminRoles'] = admin.call('GET', '/api/admin/roles?page=1')
out['adminPerm'] = admin.call('GET', f"/api/admin/roles/{r1['roleId']}/permissions/tables?schema=sales")
out['dslStatus'] = admin.call('GET', '/api/admin/dsl/status')
out['history'] = admin.call('GET', '/api/admin/dsl/history')
# 2人目の利用者のリフレッシュトークンを、ログインし直して有効なまま残す
fresh = __import__('client').Client(); fresh.login('user2@example.com', 'user2-password-123')
out['refreshCookies'] = [(c.name, c.value, c.path) for c in fresh.jar]
json.dump(out, open(sys.argv[3], 'w'), ensure_ascii=False, indent=1, sort_keys=True)
print('ok', len(out['refreshCookies']))
