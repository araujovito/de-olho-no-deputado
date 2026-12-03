#!/usr/bin/env bash
# Roda os testes do backend sem precisar de Java nem Maven instalados: tudo em container.
# O socket do Docker e montado porque o teste de integracao sobe PostgreSQL, Redis e
# LocalStack pelo Testcontainers.
set -euo pipefail
cd "$(dirname "$0")/../backend"
docker run --rm --network host \
  -v "$PWD":/app -w /app \
  -v /var/run/docker.sock:/var/run/docker.sock \
  -v deolho_maven_cache:/root/.m2 \
  -e TESTCONTAINERS_HOST_OVERRIDE=127.0.0.1 \
  maven:3.9-eclipse-temurin-21 mvn -B -ntp verify "$@"
