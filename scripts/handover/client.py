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
import json, re, sys, urllib.request, urllib.error, http.cookiejar
import os
BASE = os.environ.get('BASE', 'http://localhost:8092')

class Client:
    def __init__(self):
        self.jar = http.cookiejar.CookieJar()
        self.op = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(self.jar))
        self.token = None
    def call(self, method, path, body=None, ctype='application/json', headers=None):
        data = None
        h = {'Origin': BASE, **(headers or {})}
        if body is not None:
            data = body.encode() if isinstance(body, str) else json.dumps(body).encode()
            h['Content-Type'] = ctype
        if self.token: h['Authorization'] = 'Bearer ' + self.token
        req = urllib.request.Request(BASE + path, data=data, method=method, headers=h)
        try:
            with self.op.open(req) as r:
                text = r.read().decode()
                return r.status, (json.loads(text) if text else None)
        except urllib.error.HTTPError as e:
            text = e.read().decode()
            return e.code, (json.loads(text) if text else None)
    def login(self, email, pw):
        st, b = self.call('POST', '/api/auth/login', {'email': email, 'password': pw})
        assert st == 200, (st, b)
        self.token = b['accessToken']
        return b
    def refresh_cookie(self):
        return [c for c in self.jar if c.name.lower().startswith('mastersmith') or 'refresh' in c.name.lower()]
