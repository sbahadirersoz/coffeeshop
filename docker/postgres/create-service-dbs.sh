#!/bin/sh
# Runs once, when the postgres volume is empty. POSTGRES_DB (auth) is created by the image itself.
set -e
psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" -c "CREATE DATABASE \"$ORDER_DB_NAME\";"
psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" -c "CREATE DATABASE \"$KITCHEN_DB_NAME\";"
