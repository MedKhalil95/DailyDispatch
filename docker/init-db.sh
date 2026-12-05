#!/bin/bash
# Runs once, on the first start of the Postgres volume: one database + one least-privilege role per service.
set -euo pipefail
psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname postgres <<-EOSQL
    CREATE ROLE auth_user LOGIN PASSWORD '${AUTH_DB_PASSWORD}';
    CREATE DATABASE auth OWNER auth_user;
    CREATE ROLE dispatch_user LOGIN PASSWORD '${DISPATCH_DB_PASSWORD}';
    CREATE DATABASE dispatch OWNER dispatch_user;
EOSQL
