#!/usr/bin/env bash
# Registers (or updates) the Debezium connector that streams the files table.
#   CONNECT_URL=http://localhost:8083 DB_HOST=postgres scripts/register-connector.sh
set -euo pipefail

CONNECT_URL=${CONNECT_URL:-http://localhost:8083}
export DB_HOST=${DB_HOST:-postgres}
export CDC_USER=${CDC_USER:-debezium}
export CDC_PASSWORD=${CDC_PASSWORD:-debezium}

config=$(envsubst < "$(dirname "$0")/../deploy/debezium/files-connector.json" | jq '.config')
curl -fsS -X PUT -H 'Content-Type: application/json' \
  --data "$config" "$CONNECT_URL/connectors/storage-files-cdc/config" | jq '.name'
curl -fsS "$CONNECT_URL/connectors/storage-files-cdc/status" | jq '.connector.state, [.tasks[].state]'
