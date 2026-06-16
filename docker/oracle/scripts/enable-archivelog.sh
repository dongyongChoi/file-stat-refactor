#!/usr/bin/env bash
#
# [참고] 이 스크립트는 더 이상 표준 실행 절차에 필요하지 않습니다.
# ARCHIVELOG 전환은 Oracle 컨테이너 기동 시
# docker/oracle/startup/01_enable_archivelog.sh 가 자동으로 수행합니다.
# 컨테이너 밖에서 수동으로 ARCHIVELOG 를 켜야 하는 예외 상황을 위해 남겨둡니다.
#
set -euo pipefail

ORACLE_CONTAINER_NAME="${ORACLE_CONTAINER_NAME:-file-stat-oracle}"

docker exec "${ORACLE_CONTAINER_NAME}" mkdir -p /opt/oracle/oradata/recovery_area

docker exec -i "${ORACLE_CONTAINER_NAME}" sqlplus -s / as sysdba <<'SQL'
WHENEVER SQLERROR EXIT SQL.SQLCODE;

ALTER SYSTEM SET DB_RECOVERY_FILE_DEST_SIZE = 10G SCOPE=BOTH;
ALTER SYSTEM SET DB_RECOVERY_FILE_DEST = '/opt/oracle/oradata/recovery_area' SCOPE=SPFILE;

SHUTDOWN IMMEDIATE;
STARTUP MOUNT;
ALTER DATABASE ARCHIVELOG;
ALTER DATABASE OPEN;
ALTER PLUGGABLE DATABASE ALL OPEN;

ARCHIVE LOG LIST;
EXIT;
SQL
