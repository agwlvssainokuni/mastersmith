#!/bin/sh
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

# 見本の対象DB（PostgreSQL）: スキーマ sample と、読み取りだけのアカウント mastersmith_reader
set -eu
psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname sample <<SQL
CREATE SCHEMA sample;
CREATE TABLE sample.dept (code varchar(10) PRIMARY KEY, name varchar(40) NOT NULL);
COMMENT ON TABLE sample.dept IS '部署';
COMMENT ON COLUMN sample.dept.code IS '部署コード';
COMMENT ON COLUMN sample.dept.name IS '部署名';
CREATE TABLE sample.emp (
  id serial PRIMARY KEY,
  name varchar(40) NOT NULL,
  dept_code varchar(10) REFERENCES sample.dept(code),
  joined_at timestamptz,
  active boolean NOT NULL DEFAULT true
);
COMMENT ON TABLE sample.emp IS '社員';
COMMENT ON COLUMN sample.emp.name IS '氏名';
INSERT INTO sample.dept VALUES ('D1', '営業部'), ('D2', '開発部');
INSERT INTO sample.emp (name, dept_code, joined_at) VALUES ('山田 太郎', 'D1', now()), ('佐藤 花子', 'D2', now());
CREATE ROLE mastersmith_reader LOGIN PASSWORD '${MASTERSMITH_SAMPLE_TARGETDB_READER_PASSWORD}';
GRANT USAGE ON SCHEMA sample TO mastersmith_reader;
GRANT SELECT ON ALL TABLES IN SCHEMA sample TO mastersmith_reader;
SQL
