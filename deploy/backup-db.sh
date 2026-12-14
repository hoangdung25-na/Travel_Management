#!/usr/bin/env bash
# ==============================================================================
# DAILY POSTGRESQL BACKUP SCRIPT (Giữ 7 ngày gần nhất)
# ==============================================================================
# Cài cronjob trên VM (chạy 02:00 sáng mỗi ngày):
#   crontab -e
#   0 2 * * * /opt/travel/deploy/backup-db.sh >> /opt/backups/backup.log 2>&1
# ==============================================================================
set -euo pipefail

BACKUP_DIR="/opt/backups"
TIMESTAMP="$(date +%Y-%m-%d_%H-%M-%S)"
BACKUP_FILE="${BACKUP_DIR}/travel_db_${TIMESTAMP}.sql.gz"

mkdir -p "$BACKUP_DIR"

# Load POSTGRES_USER from /opt/travel/.env if available
POSTGRES_USER="postgres"
if [ -f /opt/travel/.env ]; then
    ENV_USER=$(grep -E '^POSTGRES_USER=' /opt/travel/.env | cut -d'=' -f2- | tr -d '"' | tr -d "'")
    if [ -n "$ENV_USER" ]; then
        POSTGRES_USER="$ENV_USER"
    fi
fi

echo "[$(date)] Starting PostgreSQL backup..."
docker exec travel-postgres pg_dumpall -U "$POSTGRES_USER" | gzip > "$BACKUP_FILE"

# Xóa bản backup cũ hơn 7 ngày
find "$BACKUP_DIR" -name "travel_db_*.sql.gz" -type f -mtime +7 -delete

echo "[$(date)] Backup completed: $BACKUP_FILE ($(du -h "$BACKUP_FILE" | cut -f1))"
