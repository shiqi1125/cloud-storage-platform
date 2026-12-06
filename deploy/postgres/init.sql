-- Databases for each service and a replication user for Debezium.
CREATE DATABASE auth;
CREATE DATABASE storage;
CREATE DATABASE share;
CREATE ROLE debezium WITH LOGIN REPLICATION PASSWORD 'debezium';
\c storage
GRANT CONNECT ON DATABASE storage TO debezium;
GRANT USAGE ON SCHEMA public TO debezium;
ALTER DEFAULT PRIVILEGES IN SCHEMA public GRANT SELECT ON TABLES TO debezium;
