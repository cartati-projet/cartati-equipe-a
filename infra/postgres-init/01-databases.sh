#!/bin/bash
# Exécuté une seule fois, à la création du volume PostgreSQL (acquirer_db est créée par POSTGRES_DB).
set -e
psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname postgres <<-SQL
  CREATE DATABASE merchant_db;
SQL
