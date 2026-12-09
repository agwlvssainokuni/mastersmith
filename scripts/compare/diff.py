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
"""scenario.py の2つの記録を、時刻・ID・トークンなどを伏せてから比べる。

使い方: python3 diff.py <original.json> <clone.json> [<report.txt>]
"""
import json
import re
import sys

UUID = re.compile(r'[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}')
JWT = re.compile(r'eyJ[\w-]+\.[\w-]+\.[\w-]+')
TS = re.compile(r'\d{4}-\d{2}-\d{2}[T ]\d{2}:\d{2}(?::\d{2}(?:\.\d+)?)?(?:Z|[+-]\d{2}:\d{2})?')
BASE = re.compile(r'http://localhost:1850[12]', re.I)
ASSET = re.compile(r'/assets/[^"\'\s]+?\.(js|css)')
COOKIE_VAL = re.compile(r'(mastersmith_refresh=)([^;]+)')
EXPIRES = re.compile(r'Expires=[^;]+')
IGNORE_HEADERS = {'vary', 'last-modified'}
TEXT_KEYS = {'detail', 'description', 'resolution'}
MASK_KEYS = {'traceId': '<TRACE>', 'accessToken': '<JWT>', 'fingerprint': None}


class Norm:
    def __init__(self):
        self.uuids = {}
        self.fps = {}

    def s(self, v):
        v = BASE.sub('<BASE>', v)
        v = JWT.sub('<JWT>', v)
        v = UUID.sub(lambda m: self.uuids.setdefault(m.group(0).lower(), f'<UUID#{len(self.uuids) + 1}>'), v)
        v = TS.sub('<TS>', v)
        v = ASSET.sub(r'/assets/<ASSET>.\1', v)
        v = COOKIE_VAL.sub(r'\1<COOKIE>', v)
        v = EXPIRES.sub('Expires=<DATE>', v)
        return v

    def v(self, x, key=None):
        if key in MASK_KEYS and isinstance(x, str):
            if key == 'fingerprint':
                return self.fps.setdefault(x, f'<FP#{len(self.fps) + 1}>')
            return MASK_KEYS[key]
        if isinstance(x, dict):
            return {k: self.v(val, k) for k, val in x.items()}
        if isinstance(x, list):
            return [self.v(i) for i in x]
        if isinstance(x, str):
            return self.s(x)
        return x


def flat(x, p=''):
    if isinstance(x, dict):
        out = {}
        if not x:
            out[p or '.'] = '{}'
        for k, v in x.items():
            out.update(flat(v, f'{p}.{k}' if p else k))
        return out
    if isinstance(x, list):
        out = {}
        if not x:
            out[p or '.'] = '[]'
        for i, v in enumerate(x):
            out.update(flat(v, f'{p}[{i}]'))
        return out
    return {p or '.': x}


def strip_text(x):
    if isinstance(x, dict):
        return {k: strip_text(v) for k, v in x.items() if k not in TEXT_KEYS}
    if isinstance(x, list):
        return [strip_text(i) for i in x]
    return x


def short(v, n=220):
    s = json.dumps(v, ensure_ascii=False) if not isinstance(v, str) else v
    return s if len(s) <= n else s[:n] + '…'


def main():
    a = json.load(open(sys.argv[1]))
    b = json.load(open(sys.argv[2]))
    out = open(sys.argv[3], 'w') if len(sys.argv) > 3 else sys.stdout
    na, nb = Norm(), Norm()
    ndiff = 0
    ign_a, ign_b, texts = set(), set(), {}
    if len(a) != len(b):
        print(f'!! record count differs: {len(a)} vs {len(b)}', file=out)
    for ra, rb in zip(a, b):
        A = {k: na.v(ra.get(k)) for k in ('path', 'status', 'headers', 'body')}
        B = {k: nb.v(rb.get(k)) for k in ('path', 'status', 'headers', 'body')}
        for X, cat in ((A, ign_a), (B, ign_b)):
            for h in IGNORE_HEADERS:
                if X['headers'] and h in X['headers']:
                    cat.add((h, X['headers'].pop(h) if h != 'last-modified' else '<present>'))
        # 説明の文（ERR-012 で文言は自由）は別に集める
        ta = {k: v for k, v in flat(A['body']).items() if k.split('.')[-1] in TEXT_KEYS}
        tb = {k: v for k, v in flat(B['body']).items() if k.split('.')[-1] in TEXT_KEYS}
        for k in set(ta) | set(tb):
            if ta.get(k) != tb.get(k):
                texts.setdefault((ta.get(k), tb.get(k)), []).append(ra['n'])
        A['body'] = strip_text(A['body'])
        B['body'] = strip_text(B['body'])
        if A == B:
            continue
        ndiff += 1
        print(f"=== #{ra['n']} [{ra['step']}] {ra['session']} {ra['method']} {A['path']}"
              + (f"  (note: {ra.get('note')})" if ra.get('note') else ''), file=out)
        if ra.get('reqBody'):
            print(f"    req: {short(ra['reqBody'], 200)}", file=out)
        if A['path'] != B['path']:
            print(f"    path: orig={A['path']} clone={B['path']}", file=out)
        if A['status'] != B['status']:
            print(f"    status: orig={A['status']} clone={B['status']}", file=out)
        fa, fb = flat(A['headers'] or {}), flat(B['headers'] or {})
        for k in sorted(set(fa) | set(fb)):
            if fa.get(k) != fb.get(k):
                print(f"    header {k}: orig={short(fa.get(k))} | clone={short(fb.get(k))}", file=out)
        fa, fb = flat(A['body']), flat(B['body'])
        keys = list(dict.fromkeys(list(fa) + list(fb)))
        shown = 0
        for k in keys:
            if fa.get(k, '<absent>') != fb.get(k, '<absent>'):
                shown += 1
                if shown <= 25:
                    print(f"    body {k}: orig={short(fa.get(k, '<absent>'))} | clone={short(fb.get(k, '<absent>'))}",
                          file=out)
        if shown > 25:
            print(f'    ... {shown - 25} more body differences', file=out)
    print(f'## {ndiff} records differ out of {min(len(a), len(b))}', file=out)
    print('## ignored headers (orig):', sorted(ign_a), file=out)
    print('## ignored headers (clone):', sorted(ign_b), file=out)
    print(f'## detail/description/resolution text differences ({len(texts)} pairs):', file=out)
    for (x, y), ns in sorted(texts.items(), key=lambda t: t[1][0]):
        print(f'  #{ns[:6]}{"…" if len(ns) > 6 else ""} ({len(ns)}x)\n     orig : {x}\n     clone: {y}', file=out)


if __name__ == '__main__':
    main()
