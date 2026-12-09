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

# MasterSmith のイメージ（PLT-081）。Gradle で作った WAR を写すだけで、イメージの中ではビルドしない。
# 先に ./gradlew :backend:bootWar を流しておく。
FROM eclipse-temurin:25.0.5_8-jre-noble@sha256:a98128a57de944a72bd31fbc79b898edd5a5864d3652071d5bbd2160ab7d7dce

RUN groupadd --gid 10001 mastersmith \
    && useradd --uid 10001 --gid 10001 --no-create-home --home-dir /app --shell /usr/sbin/nologin mastersmith \
    && mkdir -p /app/data \
    && chown -R 10001:10001 /app \
    && chmod 700 /app/data

WORKDIR /app
COPY --chown=10001:10001 backend/build/libs/mastersmith.war /app/mastersmith.war

USER 10001:10001
EXPOSE 8080

# 既定の JVM の引数の後ろに MASTERSMITH_JAVA_OPTIONS を続ける（同じ指定は後ろが勝つ）。java をプロセスの番号 1 にする。
ENTRYPOINT ["/bin/bash", "-c", "set -f; exec java -XX:MaxRAMPercentage=50.0 -XX:+ExitOnOutOfMemoryError -Duser.timezone=Asia/Tokyo -Dh2.compactThreads=1 ${MASTERSMITH_JAVA_OPTIONS} -jar /app/mastersmith.war"]

# curl・wget が無いため bash で /actuator/health を確かめる（PLT-084）
HEALTHCHECK --interval=30s --timeout=5s --retries=3 --start-period=40s --start-interval=2s \
    CMD ["/bin/bash", "-c", "exec 3<>/dev/tcp/127.0.0.1/8080 && printf 'GET /actuator/health HTTP/1.0\\r\\nHost: 127.0.0.1\\r\\n\\r\\n' >&3 && head -n 1 <&3 | grep -q ' 200 '"]
