# Aiven MySQL → Aiven PostgreSQL 무료 플랜 이전

## 배경
- Aiven for MySQL 무료 플랜이 2026-12-21에 종료되어 서비스가 꺼지고, 데이터와 백업은 이후 삭제된다고 안내됨.
- 2026-12-21 14:17 UTC부터 api.jobradar.me 응답 없음. Render에서는 `Exited with status 1`로 재시작 실패.
- Aiven 안내에서 무료로 남는 방법은 Aiven for PostgreSQL 무료 플랜(1 CPU, 1 GB RAM, 1 GB 디스크, 연결 20개)으로 옮기는 것.

## 코드 변경
- `org.postgresql:postgresql` 드라이버 추가. 로컬 개발용 MySQL 드라이버는 그대로 둠.
- `application-cloud.yml`: PostgreSQL JDBC URL(`sslmode=verify-full`, Aiven CA 인증서 검증).
- `db/schema-postgresql.sql`: 시작할 때 `IF NOT EXISTS`로 테이블과 인덱스를 만들고, `ddl-auto=validate`로 엔티티와 맞는지 검사. 빈 DB에서도 바로 뜸.
  - 통계 API용 `(status, deadline)` 복합 인덱스
  - PostgreSQL은 FK 인덱스를 자동으로 만들지 않아 `job_post_stacks`, `scraps.job_id` 인덱스 추가
- `deploy/start.sh`: PostgreSQL 드라이버는 PEM 인증서를 바로 읽으므로 keytool 트러스트스토어 생성 제거.

## 배포 순서 (Aiven·Render 콘솔에서 직접)
1. Aiven 콘솔 → 프로젝트 → Create service → PostgreSQL → Free plan.
2. 서비스 Overview에서 Host, Port, User(`avnadmin`), Password, Database(`defaultdb`), CA certificate를 확인.
3. Render → `jobradar` 서비스 → Environment에서 값 변경
   - `DB_HOST`, `DB_PORT`, `DB_PASSWORD`: 새 PostgreSQL 값
   - `DB_NAME=defaultdb`, `DB_USERNAME=avnadmin`
   - `DB_CA_CERT`: Aiven PostgreSQL CA 인증서 전체(PEM)
   - Redis(Valkey) 값은 그대로
4. 이 브랜치를 main에 머지 → Render 자동 배포. 시작 시 테이블이 만들어짐.
5. `https://api.jobradar.me/actuator/health`가 `UP`인지 확인.

## 확인한 것 (로컬 PostgreSQL 16 + TLS 검증, Valkey 8)
- 빈 DB에서 기동, 재기동(스키마 재실행) 모두 정상
- 공고 목록·검색·필터·정렬, 통계 5종, 회원가입·로그인, 스크랩 등록·상태 변경·삭제
- `close-expired-jobs` 배치
- 단위 테스트 70개 통과(통합 테스트 1개는 기존대로 비활성)
- 사람인·잡코리아 실제 수집(`daily-crawling`)은 네트워크 제약으로 돌려 보지 못함
