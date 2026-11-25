# 홈 통계 API 서버 1단계 (2026-11-25)

## 승인 범위와 완료 지점

- 사용자 승인: 홈 통계 API 서버 개발을 한 단계로 진행.
- GET `/api/v1/users/me/home`와 HomeResponse·HomeController·HomeService 추가, 기존 RideSessionMemberRepository에 집계·최근 조회 추가.
- 로그인 사용자의 FINISHED 참여 기록만 사용한다. 전체 통계 집계 1회와 최근 3개 조회 1회로 구성하며 전체 이력을 메모리로 읽지 않는다.
- 총 거리 합계, 저장된 개인 평균 속도의 산술평균, 완료 참여 횟수, 마지막 시작일, 최근 3개를 함께 반환한다.
- 거리·속도 NULL은 각 집계에서 제외하고 최근 목록에는 null로 유지한다. 저장된 0은 집계에 포함한다. 집계할 값이 없으면 0, 완료 이력이 없으면 마지막 날짜 null·최근 목록 빈 배열이다.
- 미저장 FINISHED 참여도 횟수·마지막 날짜·최근 목록에 포함한다. 이후 기록 저장 결과는 다음 GET에 반영한다.
- 평균은 HALF_UP 소수 둘째 자리, 날짜·시각은 Asia/Seoul, 최근 정렬은 시작 시각·세션 ID 내림차순이다.
- DB 스키마·Entity·인증 설정·WebSocket·기존 주행 변경 API와 Android 앱은 수정하지 않았다. 커밋·푸시·브랜치 변경 없음.
- 계약의 원본은 [API_SPEC.md 4.1](API_SPEC.md#41-개인-주행-통계-및-최근-라이딩-조회)이다.

## 검증

- HomeQueryIntegrationTests 3개: 실제 로컬 MySQL·JPA 집계와 제한 조회, 타 사용자·READY/RIDING 제외, 최근 최대 3개·동일 시각 정렬, 한국 날짜 경계, 빈 기록, 0과 NULL 구분, 저장 후 다음 조회 반영. 생성한 데이터는 테스트 트랜잭션 롤백으로 정리한다.
- HomeControllerTests 2개: 미인증·잘못된 JWT 거부, JWT 사용자 사용 및 userId 쿼리 무시, 지정 필드·숫자·날짜·NULL 직렬화. MockMvc와 가짜 Service를 사용하는 Controller 검증이다.
- 신규 5개 테스트 통과. 이어 전체 `test build --offline` 성공: 테스트 XML 합계 138개 중 115개 통과, 실패·오류 0개, 23개 건너뜀. `RIDEMATE_LIVE_TEST`를 활성화하지 않아 환경변수로 보호된 기존 live 테스트는 이번에 실행하지 않았다.
- `git diff --check` 통과. 기존 deprecated API·JVM class sharing 경고가 출력되었다.

실행 환경: 기존 사용자 Gradle 캐시, Microsoft JDK 17, Gradle 9.7.1. 새 라이브러리나 빌드 설정 변경 없음.

```powershell
$env:GRADLE_USER_HOME='C:/Users/jdh45/.gradle'
$env:JAVA_HOME='C:/Users/jdh45/.jdks/ms-17.0.17'
.\gradlew.bat test build --console=plain --offline
```

## 남은 범위와 다음 작업

- Android 메인 데이터는 아직 샘플이며 이번 서버 개발에 앱 연동은 포함하지 않았다.
- 다음 작업은 별도 승인 후 앱 Home Repository/API 연결, 진입·복귀 GET, 로딩·빈 결과·오류·NULL 표시를 구현하는 것이다. 저장 완료 직후의 실시간 갱신은 요구하지 않는다.
- 이번 신규 API는 실제 MySQL 조회와 MockMvc 응답을 각각 검증했다. Android·실기기·외부 네트워크 및 대량 데이터 성능은 미검증이다.
