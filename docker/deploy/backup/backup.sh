#!/usr/bin/env bash
set -euo pipefail

# FlyTodo 一键数据备份脚本（备份 SQLite 数据库与全部原图/缩略图/封面）
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
DOCKER_DIR="$(cd "${SCRIPT_DIR}/../.." && pwd)"
BACKUP_DIR="${DOCKER_DIR}/backups"
TIMESTAMP="$(date +%Y%m%d_%H%M%S)"
TARGET_DIR="${BACKUP_DIR}/flytodo_${TIMESTAMP}"

mkdir -p "${TARGET_DIR}"

echo "[1/2] 正在执行 SQLite 一致性在线备份..."
if docker compose -f "${DOCKER_DIR}/docker-compose.yml" ps --status running backend >/dev/null 2>&1; then
  docker compose -f "${DOCKER_DIR}/docker-compose.yml" exec -T backend \
    python3 -c "import sqlite3; src=sqlite3.connect('/data/flytodo.db'); dst=sqlite3.connect('/tmp/flytodo_backup.db'); src.backup(dst); dst.close(); src.close()"
  docker compose -f "${DOCKER_DIR}/docker-compose.yml" cp backend:/tmp/flytodo_backup.db "${TARGET_DIR}/flytodo.db"
  docker compose -f "${DOCKER_DIR}/docker-compose.yml" exec -T backend rm -f /tmp/flytodo_backup.db
elif [ -f "${DOCKER_DIR}/data/flytodo.db" ]; then
  cp "${DOCKER_DIR}/data/flytodo.db" "${TARGET_DIR}/flytodo.db"
else
  echo "未找到数据库文件 /data/flytodo.db" >&2
  exit 1
fi

echo "[2/2] 正在归档上传图片目录..."
if [ -d "${DOCKER_DIR}/data/uploads" ]; then
  tar -czf "${TARGET_DIR}/uploads.tar.gz" -C "${DOCKER_DIR}/data" uploads
fi

ARCHIVE_FILE="${BACKUP_DIR}/flytodo_backup_${TIMESTAMP}.tar.gz"
tar -czf "${ARCHIVE_FILE}" -C "${BACKUP_DIR}" "flytodo_${TIMESTAMP}"
rm -rf "${TARGET_DIR}"

echo "备份完成: ${ARCHIVE_FILE}"
