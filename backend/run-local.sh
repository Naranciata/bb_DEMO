#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")"

export BB_DB_URL="${BB_DB_URL:-jdbc:mariadb://localhost:3306/bb_demo}"
export BB_DB_USER="${BB_DB_USER:-bb_user}"
export BB_DB_PASSWORD="${BB_DB_PASSWORD:-NuovaPasswordLocale2026}"

if [ "${1:-}" = "--test" ]; then
  mvn test
else
  mvn -q test-compile
fi

CLASSPATH_DEPS="$(mvn -q dependency:build-classpath -Dmdep.outputFile=/dev/fd/1)"
exec java -cp "target/classes:${CLASSPATH_DEPS}" com.bbdemo.ApiServer
