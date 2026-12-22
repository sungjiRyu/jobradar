#!/bin/sh
set -eu

# Aiven PostgreSQL CA 인증서(PEM)를 파일로 저장해 JDBC sslrootcert로 넘긴다.
# Valkey/외부 HTTPS는 JVM 공인 CA 사용.
if [ -n "${DB_CA_CERT:-}" ]; then
    umask 077
    ca_file=$(mktemp /tmp/jobradar-db-ca.XXXXXX.pem)
    printf '%s\n' "$DB_CA_CERT" > "$ca_file"
    export DB_CA_CERT_PATH="$ca_file"
fi

exec java -jar "${APP_JAR_PATH:-/app/app.jar}" "$@"
