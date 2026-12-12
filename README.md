# File Stat Refactor

대용량 파일 데이터 기반 통계/분석 기능을 더 안정적이고 확장 가능한 구조로 재설계하는 백엔드 토이 프로젝트입니다.

이 프로젝트는 회사 프로젝트의 코드나 구조를 그대로 옮긴 것이 아닙니다. 기존 회사 프로젝트에서 아쉬웠던 대시보드 통계 생성 방식, 대용량 파일 분석 스캔 처리 방식, SMS 발송 임계치 제어 문제를 바탕으로, 다른 기술 스택과 구조를 사용해 새로 재구현하는 것을 목표로 합니다.

## 기술 스택

| 구분 | 기술 |
| --- | --- |
| Language | Java 21 |
| Framework | Spring Boot 3.5.x |
| Persistence | Spring Data JPA |
| Database | Oracle |
| Messaging | Kafka |
| Change Data Capture | Raw CDC |
| Cache / Lock / Rate Limit | Redis |
| Build | Gradle |
| Test | JUnit 5, Spring Kafka Test |
| Optional | Testcontainers |

## 기존 설계의 문제점과 개선 포인트

이 프로젝트는 기존 회사 프로젝트와 다른 기술 스택으로 기능을 재구현하되, 단순 포팅에 머무르지 않고 운영 상황에서 문제가 될 수 있는 구조를 분리하고 정합성, 성능, 장애 복구 관점에서 다시 설계하는 것을 목표로 합니다.

### 1. 대시보드 진입, 변경기록, 통계 생성 책임의 분산

기존 구조에서는 사용자가 대시보드 화면에 진입하는 시점에 통계 생성 로직이 함께 수행되었습니다. 화면 조회 요청과 무거운 통계 생성 작업이 같은 흐름에 묶이면 트래픽 증가 시 화면 응답이 느려지고, 같은 계정 또는 같은 기준의 통계 생성 요청이 짧은 시간에 중복 실행될 수 있습니다.

또한 업로드, 복사, 이동, 삭제처럼 파일 정보 상태가 변경될 때마다 MyBatis interceptor로 변경기록 테이블에 기록하고, 이후 배치를 통해 통계 데이터에 `MERGE`하는 구조가 있었습니다. 이 방식은 애플리케이션 레벨에서 변경 의도를 기록할 수 있다는 장점이 있지만, 파일 상태를 변경하는 서버가 3개라면 interceptor 설정, 배포, 변경 누락 여부를 모든 서버에서 함께 관리해야 합니다.

개선 방향은 화면 진입 요청과 통계 생성 작업을 분리하고, 파일 변경 감지는 Raw CDC 방식으로 중앙화하는 것입니다. Oracle에 커밋된 파일 정보 변경을 CDC로 감지해 Kafka로 발행하고, Consumer가 변경 이벤트를 통계 갱신 이벤트로 변환해 비동기로 처리합니다. 대시보드 요청은 통계 생성 실행이 아니라 현재 상태와 마지막 생성 결과 조회에 집중하도록 설계합니다.

### 2. 대용량 파일 분석 스캔 기능의 동시 사용 부하

기존 구조에서도 원본 데이터는 정합성을 우선하는 원장 모델로 유지하고, 분석 결과는 별도의 비정규화 테이블에 저장하고 있었습니다. 조회 API 역시 분석 결과 테이블을 기준으로 동작하며, 필터 조건과 정렬 조건에 맞는 복합 인덱스와 페이징 전략이 설계되어 있었습니다.

문제는 중복 파일, 오래된 파일, 대용량 파일 조회를 위해 분석 결과를 생성하거나 갱신하는 스캔 기능입니다. 동시에 많은 사용자가 스캔을 요청하면 같은 계정 또는 같은 조건에 대한 스캔이 반복 실행될 수 있고, 스캔 작업 처리량 증가로 서버와 DB 부하가 커질 수 있습니다.

개선 방향은 스캔 요청 접수와 실제 스캔 실행을 분리하는 것입니다. 스캔 요청은 상태 테이블에 기록하고, 동일 계정과 동일 스캔 조건에 대한 중복 실행은 Redis 선점 로직과 DB Unique 제약으로 제어합니다. 실제 스캔은 비동기 Worker 또는 Kafka Consumer가 처리하고, 사용자는 스캔 상태와 마지막 완료 결과를 조회하도록 설계합니다.

### 3. DB Lock과 `count(*)` 기반 SMS 임계치 체크 비용

초기 구조에서는 SMS 발송이 완료된 뒤 카운트를 증가시키는 방식이었습니다. 이 경우 짧은 시간에 여러 요청이 동시에 들어오면 각 요청이 아직 증가되지 않은 이전 카운트를 기준으로 제한을 통과할 수 있고, 결과적으로 `1분 10건` 제한이 깨질 수 있었습니다.

이 문제는 `SELECT FOR UPDATE`를 사용해 동시에 들어온 요청을 순차적으로 처리하고, 1분 이내 테이블에 insert된 발송 건수를 `count(*)`로 확인하는 방식으로 막고 있었습니다. 정합성 측면에서는 제한을 지킬 수 있지만, 요청마다 DB Lock을 획득하고 건수 조회 쿼리를 수행해야 하므로 트래픽이 증가하면 DB 부하와 대기 시간이 커질 수 있습니다.

개선 방향은 1분 이내 발송 가능 여부 판단을 Redis 원자 연산 기반으로 옮겨 DB Lock과 반복적인 `count(*)` 의존도를 줄이는 것입니다. Redis의 TTL, 카운터, Sorted Set 또는 Lua Script를 활용해 빠르게 제한을 판단하고, DB에는 실제 발송 이력과 감사 가능한 결과를 남기는 구조를 검토합니다.

## 프로젝트 목표

### 1. 대시보드 통계 생성 개선

기존 구조에서는 전통적인 Spring MVC 기반 웹 애플리케이션에서 사용자가 대시보드 페이지에 진입할 때 통계 생성을 수행했습니다. 트래픽이 증가하면 화면 응답 지연, 서버 부하 증가 문제가 발생할 수 있습니다.

이 프로젝트에서는 대시보드 진입 요청과 통계 생성 작업을 분리하고, 파일 변경 감지는 Raw CDC 기반 이벤트 흐름으로 전환합니다.

- 대시보드 요청은 통계 상태와 마지막 생성 결과 조회에 집중합니다.
- Oracle에 커밋된 파일 정보 변경을 Raw CDC로 감지해 Kafka에 발행합니다.
- Consumer가 CDC 이벤트를 통계 갱신 이벤트로 변환하고 비동기로 통계를 생성하거나 갱신합니다.
- MyBatis interceptor 기반 변경기록 로직을 각 서버에 유지해야 하는 부담을 줄입니다.
- 동일 계정 또는 동일 통계 기준에 대한 중복 이벤트와 중복 갱신 작업은 Redis와 DB Unique 제약으로 방지합니다.
- Consumer는 중복 CDC 이벤트나 중복 Kafka 메시지를 받아도 같은 결과를 보장하도록 멱등하게 설계합니다.
- 사용자는 통계 갱신 중 상태와 마지막 생성된 통계를 조회할 수 있습니다.

### 2. 대용량 파일 분석 스캔 처리 개선

현재 구조는 원본 데이터와 분석 결과 테이블이 분리되어 있고, 조회 API는 분석 결과 테이블을 기준으로 동작합니다. 개선 대상은 중복 파일, 오래된 파일, 대용량 파일 분석 결과를 생성하거나 갱신하는 스캔 기능입니다.

이 프로젝트에서는 스캔 요청이 동시에 많이 들어오는 상황에서도 서버와 DB 부하를 제어할 수 있는 구조를 설계합니다.

- 스캔 요청과 실제 스캔 실행을 분리합니다.
- 동일 계정 또는 동일 스캔 조건에 대한 중복 실행을 방지합니다.
- 스캔 상태를 저장해 진행 중, 완료, 실패 상태를 조회할 수 있게 합니다.
- 최근 완료된 분석 결과가 있다면 불필요한 재스캔을 피합니다.
- 분석 결과 조회는 기존 비정규화 테이블, 복합 인덱스, 페이징 전략을 기준으로 유지합니다.

### 3. SMS 발송 임계치 제어 개선

초기 구조에서는 발송 완료 후 카운트를 증가시키는 방식이었기 때문에 짧은 시간에 다수 요청이 동시에 들어오면 `1분 10건` 제한을 우회할 수 있었습니다. 이후 `SELECT FOR UPDATE`로 요청을 순차 처리하고, 1분 이내 발송 이력 테이블의 건수를 `count(*)`로 확인해 제한을 지키는 방식으로 보완했습니다.

이 프로젝트에서는 기존 DB Lock + `count(*)` 방식의 정합성은 유지하되, Redis를 도입했을 때 임계치 판단 비용과 Lock 대기 시간을 얼마나 줄일 수 있는지 검토합니다.

- Redis 기반 Rate Limit 방식을 검토합니다.
- 기존 `SELECT FOR UPDATE` + `count(*)` 방식과 장단점을 비교합니다.
- 동시 요청 상황에서도 `1분 10건` 제한이 정확히 지켜지도록 설계합니다.
- 실패, 롤백, TTL, 재시도, 발송 이력 저장 시점을 함께 고려합니다.

## 대시보드 통계 갱신 구조

기존 MyBatis interceptor 가 하던 "변경 전후 기록"을 CDC 가 대신한다. 통계는 **기준 통계 + 미반영 변경분(delta)** 으로 계산한다.

```
[FileService] 업로드/휴지통/삭제 ──커밋──▶ Oracle ──CDC──▶ Kafka(FILES 토픽)
                                                            │
                                          [FileChangeCdcConsumer] delta 계산 → FILE_STAT_DELTA
                                                            │
                      ┌─────────────────────────────────────┴───────────────────┐
         [새벽 03:00 배치] 전날까지의 delta 를                        [실시간 조회]
         USER_FILE_STAT 에 MERGE + merged_until 갱신                  기준 통계 + merged_until 이후 delta
```

| 테이블 | 역할 |
| --- | --- |
| `FILE_STAT_DELTA` | 상태 변경 1건의 사용자별 증감값. `(event_key, user_id)` 유니크로 중복 이벤트 방지, `delta_date` 는 **저장 시각** 기준 |
| `USER_FILE_STAT` | 사용자별 기준 통계. 새벽 배치만 갱신하며 `merged_until` 까지의 delta 가 반영되어 있음 |

- **delta 계산**: `변경 후 기여분 − 변경 전 기여분`. ACTIVE=(1, size, 0, 0), TRASHED=(0, 0, 1, size), DELETED=0. FILES 이벤트만 사용하고 크기는 FILE_HIST 에서 조회한다.
- **전제**: file_size 는 변하지 않고, FILES 와 FILE_HIST 는 같은 트랜잭션에서 저장되며, 물리 삭제는 없다.
- **배치**: `merged_until < delta_date <= 전날` 범위만 Oracle MERGE 한 문장으로 반영한다. 재실행해도 중복 반영되지 않고, 오늘 날짜까지의 MERGE 는 거부한다.
- **조회**: 기준 통계와 delta 를 한 SQL 문장으로 읽어 배치와 겹쳐도 중복/누락이 없다. 배치가 늦거나 실패해도 값은 맞다.

| API | 설명 |
| --- | --- |
| `GET /users/{userId}/file-stats` | 실시간 통계 (`mergedUntil`, `pendingDeltaCount` 포함) |
| `POST /internal/file-stats/merge[?until=yyyy-MM-dd]` | local 프로필 전용. 새벽 배치를 수동 실행 (기본값: 전날까지) |

## 로컬 실행 및 CDC Consumer 테스트

신규 개발자는 아래 두 단계만으로 전체 환경(Oracle ARCHIVELOG + Kafka + Debezium 커넥터)을 구성할 수 있습니다.

```bash
docker compose up -d
./gradlew bootRun --args='--spring.profiles.active=local'
```

- `docker compose up -d` 시점에 Oracle 컨테이너가 기동되면서 `/container-entrypoint-startdb.d`에 마운트된 스크립트(`docker/oracle/startup/01_enable_archivelog.sh`)가 자동으로 `ARCHIVELOG` 모드를 켭니다. 이미 켜져 있으면 건너뜁니다.
- Spring Boot가 기동되면 `DebeziumConnectorInitializer`가 Kafka Connect REST(8083)가 준비될 때까지 대기한 뒤, `src/main/resources/connectors/oracle-connector.json` 정의로 Debezium 커넥터를 자동 등록합니다. `PUT`으로 등록하므로 여러 번 실행해도 중복 에러 없이 멱등하게 동작합니다.

커넥터 자동 등록을 끄고 싶다면 `app.connect.enabled=false`로 설정하면 됩니다.

## 로컬 접속 정보

| 항목 | 값 |
| --- | --- |
| Application | `http://localhost:8080` |
| Oracle JDBC | `jdbc:oracle:thin:@localhost:1521/FREEPDB1` |
| Oracle App User | `FILE_STAT` / `FileStat1234` |
| Kafka Bootstrap Servers | `localhost:9092` |
| Consumer Group | `file-stat-refactor-local` |
| Kafka Connect REST | `http://localhost:8083` |
| Debezium Connector Name | `file-stat-oracle-connector` |
| Debezium Topic Prefix | `file-stat` |
| Files Topic | `file-stat.FILE_STAT.FILES` |
| File History Topic | `file-stat.FILE_STAT.FILE_HIST` |
| Folder Topic | `file-stat.FILE_STAT.FOLDER` |

Oracle과 Kafka 데이터를 모두 지우고 처음부터 다시 테스트하려면 아래의 완전 초기화 절차를 따릅니다.

## 완전 초기화 후 재시도

CDC 테스트 중 Connector 상태가 꼬였거나, Oracle이 `ARCHIVELOG`로 전환되지 않았거나, Debezium 권한/스키마 초기화가 애매하다면 아래 순서로 깨끗하게 다시 시작합니다.

먼저 실행 중인 Spring Boot 터미널을 `Ctrl+C`로 종료합니다.

Docker Compose 컨테이너와 볼륨을 삭제합니다. 이 명령은 Oracle 데이터와 Kafka 토픽/오프셋을 모두 지웁니다.

```bash
docker compose down -v --remove-orphans
```

프로젝트 볼륨이 남아 있는지 확인합니다.

```bash
docker volume ls --filter name=file-stat-
```

`file-stat-oracle-data` 또는 `file-stat-kafka-data`가 남아 있다면 직접 삭제합니다.

```bash
docker volume rm file-stat-oracle-data file-stat-kafka-data
```

Kafka Connect 이미지를 완전히 다시 빌드하고 싶다면 캐시 없이 빌드합니다.

```bash
docker compose build --no-cache kafka-connect
```

그 다음 인프라를 다시 띄우고 컨테이너 상태를 확인합니다.

```bash
docker compose up -d --build oracle kafka kafka-connect
docker compose ps
```

Oracle 컨테이너가 `healthy` 상태가 되면 Spring Boot를 실행합니다. `ARCHIVELOG` 전환은 Oracle 컨테이너 기동 시 자동으로 처리되고, Debezium 커넥터는 Spring Boot 기동 시 자동으로 등록됩니다.

```bash
./gradlew bootRun --args='--spring.profiles.active=local'
```

> 참고: 커넥터를 수동으로 등록/확인하고 싶다면 Kafka Connect REST를 직접 호출할 수 있습니다. 아래 JSON은 `name`/`config` 래핑 형태이므로 `POST /connectors`로 전달합니다.
>
> ```bash
> curl -i -X POST \
>   -H "Accept:application/json" \
>   -H "Content-Type:application/json" \
>   http://localhost:8083/connectors \
>   -d @src/main/resources/connectors/oracle-connector.json
> ```