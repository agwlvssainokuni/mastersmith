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

# 見本の対象DB（MySQL・MariaDB）: データベース sample と、読み取りだけのアカウント mastersmith_reader
set -eu
CLIENT=mysql
command -v mysql >/dev/null 2>&1 || CLIENT=mariadb
"$CLIENT" -uroot -p"$MASTERSMITH_SAMPLE_TARGETDB_ADMIN_PASSWORD" <<SQL
CREATE DATABASE sample;
CREATE TABLE sample.dept (code varchar(10) PRIMARY KEY COMMENT '部署コード', name varchar(40) NOT NULL COMMENT '部署名') COMMENT '部署';
CREATE TABLE sample.emp (
  id int AUTO_INCREMENT PRIMARY KEY,
  name varchar(40) NOT NULL COMMENT '氏名',
  dept_code varchar(10),
  joined_at timestamp NULL,
  active tinyint(1) NOT NULL DEFAULT 1,
  FOREIGN KEY (dept_code) REFERENCES sample.dept (code)
) COMMENT '社員';
INSERT INTO sample.dept VALUES ('D1', '営業部'), ('D2', '開発部');
INSERT INTO sample.emp (name, dept_code, joined_at) VALUES ('山田 太郎', 'D1', now()), ('佐藤 花子', 'D2', now());
CREATE USER 'mastersmith_reader'@'%' IDENTIFIED BY '${MASTERSMITH_SAMPLE_TARGETDB_READER_PASSWORD}';
GRANT SELECT, SHOW VIEW ON sample.* TO 'mastersmith_reader'@'%';
SQL
