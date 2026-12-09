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

"""CI の実行の要約（規模・テストの件数・カバレッジ）を Markdown で出す（PLT-094）。無い報告は「—」にする。"""

import csv
import glob
import json
import os
import xml.etree.ElementTree as ET

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))


def path(*parts):
    return os.path.join(ROOT, *parts)


def lines_of(pattern):
    total = 0
    for f in glob.glob(path(pattern), recursive=True):
        with open(f, encoding="utf-8", errors="replace") as fh:
            total += sum(1 for line in fh if line.strip())
    return total


def junit(directory):
    tests = failures = skipped = 0
    for f in glob.glob(path(directory, "*.xml")):
        root = ET.parse(f).getroot()
        tests += int(root.get("tests", 0))
        failures += int(root.get("failures", 0)) + int(root.get("errors", 0))
        skipped += int(root.get("skipped", 0))
    return (tests, failures, skipped) if tests else None


def vitest():
    f = path("frontend", "coverage", "vitest-results.json")
    if not os.path.exists(f):
        return None
    d = json.load(open(f, encoding="utf-8"))
    return d.get("numTotalTests", 0), d.get("numFailedTests", 0), d.get("numPendingTests", 0)


def jacoco():
    f = path("backend", "build", "reports", "jacoco", "coverageReport", "coverageReport.csv")
    if not os.path.exists(f):
        return None
    lm = lc = bm = bc = 0
    with open(f, encoding="utf-8") as fh:
        for row in csv.DictReader(fh):
            lm += int(row["LINE_MISSED"])
            lc += int(row["LINE_COVERED"])
            bm += int(row["BRANCH_MISSED"])
            bc += int(row["BRANCH_COVERED"])
    return 100.0 * lc / max(lm + lc, 1), 100.0 * bc / max(bm + bc, 1)


def frontend_coverage():
    f = path("frontend", "coverage", "coverage-summary.json")
    if not os.path.exists(f):
        return None
    total = json.load(open(f, encoding="utf-8"))["total"]
    return total["lines"]["pct"], total["branches"]["pct"]


def fmt_tests(r):
    return "—" if r is None else f"{r[0]} 件（失敗 {r[1]}・飛ばし {r[2]}）"


def fmt_cov(r):
    return "—" if r is None else f"行 {r[0]:.1f}%・分岐 {r[1]:.1f}%"


print("## MasterSmith の検査の要約\n")
print("| 項目 | 値 |")
print("|---|---|")
print(f"| Java の本体の行数 | {lines_of('backend/src/main/java/**/*.java')} |")
print(f"| Java のテストの行数 | {lines_of('backend/src/test/java/**/*.java')} |")
print(f"| 画面の行数（テストを含む） | {lines_of('frontend/src/**/*.ts') + lines_of('frontend/src/**/*.tsx')} |")
print(f"| 単体テスト（JUnit） | {fmt_tests(junit('backend/build/test-results/test'))} |")
print(f"| 結合テスト（JUnit） | {fmt_tests(junit('backend/build/test-results/integrationTest'))} |")
print(f"| 画面のテスト（Vitest） | {fmt_tests(vitest())} |")
print(f"| バックエンドのカバレッジ | {fmt_cov(jacoco())} |")
print(f"| 画面のカバレッジ | {fmt_cov(frontend_coverage())} |")
