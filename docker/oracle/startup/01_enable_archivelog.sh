#!/usr/bin/env bash
#
# Oracle 컨테이너가 기동되어 DB가 준비된 직후 자동 실행되는 스크립트.
# gvenzl/oracle-free 이미지의 /container-entrypoint-startdb.d 메커니즘을 사용한다.
# 매 기동마다 실행되므로 이미 ARCHIVELOG 모드라면 즉시 종료하도록 멱등하게 작성한다.
#
set -euo pipefail

echo "CONTAINER: checking ARCHIVELOG mode..."

LOG_MODE=$(sqlplus -s / as sysdba <<'SQL'
set heading off feedback off pagesize 0 verify off echo off
select trim(log_mode) from v$database;
exit;
SQL
)

LOG_MODE=$(echo "${LOG_MODE}" | tr -d '[:space:]')

if [ "${LOG_MODE}" = "ARCHIVELOG" ]; then
  echo "CONTAINER: ARCHIVELOG already enabled. skip."
  exit 0
fi

echo "CONTAINER: enabling ARCHIVELOG mode..."

mkdir -p /opt/oracle/oradata/recovery_area

sqlplus -s / as sysdba <<'SQL'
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

echo "CONTAINER: ARCHIVELOG mode enabled."
