#!/bin/sh
set -eu
psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname postgres <<'SQL'
\getenv erp_password ERP_DB_PASSWORD
\getenv site_password SITE_DB_PASSWORD
create role carreira login password :'erp_password';
create role danilo login password :'site_password';
create database carreira owner carreira;
create database danilo_carreira owner danilo;
revoke connect on database carreira from public;
revoke connect on database danilo_carreira from public;
\connect danilo_carreira
create extension pgcrypto;
set role danilo;
\i /seed/site-schema.sql
\i /seed/site-fixtures.sql
\connect carreira
create extension pgcrypto;
SQL
