#!/usr/bin/env bash
# Creates the application topics with production settings.
set -euo pipefail
BOOTSTRAP=${KAFKA_BOOTSTRAP:-localhost:9092}
RF=${REPLICATION_FACTOR:-3}

create() {
  kafka-topics.sh --bootstrap-server "$BOOTSTRAP" --create --if-not-exists \
    --topic "$1" --partitions "$2" --replication-factor "$RF" ${3:+--config "$3"}
}

create file.uploaded 12
create file.content.extracted 12
create file.uploaded.DLT 3 retention.ms=1209600000   # 14 days to investigate and replay
