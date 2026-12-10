<div align="center">
  <img width="96" height="96" alt="Watchtower 로고" src="frontend/public/watchtower-icon.png" />
  <h1>Watchtower</h1>
  <p><strong>매일 새로고침하시죠? 이제 변화가 생기면 먼저 알려드릴게요!</strong></p>
  <p>등록한 웹 페이지를 대신 지켜보다가 바뀌면,<br/>바뀐 곳을 칠한 비교 스크린샷과 AI 요약을 Discord DM으로 보내 주는 서비스</p>
  <p>운영 <a href="https://watchtower.boo">watchtower.boo</a> | 개발 <a href="https://dev.watchtower.boo">dev.watchtower.boo</a></p>
</div>

|                |                                                                                                                     |
|----------------|---------------------------------------------------------------------------------------------------------------------|
| **기간**       | 2026.06 – 운영 중                                                                                                   |
| **인원**       | 1인 (기획, 설계, 개발, 인프라, 배포, 운영)                                                                          |
| **사용자**     | 2명 (본인과 친구 1명)                                                                                               |
| **계기**       | 2026년 서울시 청년지원금 공고를 놓친 경험                                                                           |
| **작업 방식**  | GitHub rulesets로 Git Flow를 강제하고 칸반 이슈마다 브랜치와 PR을 만들며 PR마다 lint, 테스트 CI와 Codex 리뷰를 거침 |
| **백엔드**     | Kotlin 2.3, Spring Boot 4.1, Spring Data JPA, Querydsl, Flyway, Spring Session JDBC                                 |
| **크롤러**     | NestJS, Playwright (Chromium)                                                                                       |
| **프론트엔드** | Next.js 16, React 19, shadcn/ui                                                                                     |
| **데이터**     | PostgreSQL, OCI Object Storage                                                                                      |
| **인프라**     | OCI (ARM 인스턴스, Queue, Vault), Dokku, GHCR, GitHub Actions                                                       |
| **외부 연동**  | Discord (OAuth2, JDA), Cloudflare Workers AI, Slack                                                                 |
| **코드 검사**  | detekt (ktlint 포함), oxlint, ESLint, Prettier                                                                      |
| **모니터링**   | cAdvisor, Prometheus, Alertmanager, Spring Boot Actuator                                                            |

## 실제 화면

| 웹 대시보드                                                                                                           | 변화 감지 DM                                                                                                  |
|-----------------------------------------------------------------------------------------------------------------------|---------------------------------------------------------------------------------------------------------------|
| <img alt="타워 목록, 최근 AI 요약, 시간대별 변화 기록을 보여 주는 웹 대시보드" src="docs/images/web-dashboard.png" /> | <img alt="키워드가 나타난 곳을 칠한 스크린샷과 AI 요약이 담긴 Discord DM" src="docs/images/discord-dm.png" /> |
| 타워마다 최근 AI 요약과 시간대별 변화 기록을 한눈에 봐요                                                              | 감지 조건에 해당하는 곳만 칠한 스크린샷과 AI 요약을 DM으로 받아요                                             |

| 백엔드 메모리 모니터링                                                                                                                                                      |
|-----------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| <img alt="dev, prod 백엔드의 힙, 힙 외 영역, 커널 기준 사용량, 컨테이너 메모리 제한을 한 그래프로 보여 주는 Prometheus 화면" src="docs/images/jvm-memory-monitoring.png" /> |
| JVM 메모리를 영역별로 나눠 컨테이너 메모리 제한과 함께 봐요                                                                                                                 |

## 아키텍처

```mermaid
flowchart TB
    user([사용자]) --> frontend

    subgraph app [앱 서버]
        frontend[Next.js BFF] -->|API 호출| backend[Spring Boot API]
        monitoring[cAdvisor, Prometheus, Alertmanager] -.->|컨테이너, JVM 지표 수집| backend
    end

    subgraph external [외부 서비스]
        ai[Workers AI]
        discord[Discord]
        slack[Slack]
    end

    database[(PostgreSQL)]

    subgraph oci [OCI]
        queue[[요청, 결과 큐]]
        storage[(Object Storage)]
    end

    subgraph crawlerHost [크롤러 서버]
        crawler[Playwright]
    end

    backend -->|변화 요약| ai
    backend -->|알림 DM| discord
    backend -->|오류 알림| slack
    backend --> database
    backend <-->|크롤링 요청, 결과| queue
    backend -->|스냅샷 조회, 칠한 스크린샷 저장| storage
    queue <--> crawler
    crawler -->|텍스트, 스크린샷 업로드| storage
    crawler -->|오류 알림| slack
    monitoring -->|OOM, 메모리 알림| slack
```

## 변화 감지 사이클

```mermaid
sequenceDiagram
    autonumber
    participant B as 백엔드
    participant Q as OCI Queue
    participant C as 크롤러
    participant D as Discord
    B ->> B: 1분마다 실행할 타워 선점 (FOR UPDATE SKIP LOCKED)
    B ->> Q: 크롤링 요청 (직전 해시 포함), 결과 기한 10분
    Q ->> C: 요청 전달
    C ->> C: 리다이렉트까지 내부망 주소 검사 후 렌더링
    alt 직전 해시와 같음
        C ->> Q: 변화 없음 (업로드 생략)
    else 달라짐
        C ->> Q: 텍스트, 스크린샷, 칠할 수 있는 위치 저장 후 결과 발행
    end
    Q ->> B: 결과 수신
    B ->> B: 감지 조건 판단, AI 요약, 조건에 해당하는 변화만 하이라이트
    B ->> B: 알림 시도 자체를 영속화
    B ->> D: 알림 스케줄러가 DM 발송 (실패 시 지수 백오프, 최대 5회)
    B ->> B: 발송 성공 이벤트로 마지막 알림 시각 기록
    Note over B: 기한 안에 결과가 없으면 타워를 ERROR로 전환
```

## 운영 트러블슈팅

운영 중 겪은 장애의 원인을 찾고 재발을 막은 기록입니다.

- [prod 백엔드가 앱 로그 없이 13~15분마다 종료되어, 힙 상한만 정하는 MaxRAMPercentage 75%가 1GiB 컨테이너에서 힙 외 메모리 몫을 남기지 못한 원인을 찾아 50%로 낮추고 컨테이너별 OOM 알림을 구축한 뒤, 같은 조건의 로컬 재현으로 수정 효과를 확인](https://github.com/byeongminbae/watchtower/issues/122)

## 설계 결정 기록

"X를 하려 했지만 Y 때문에 Z로 정한" 기록입니다. 자세한 기록은 아래 링크를 누르시면 보실 수 있습니다.

- [Quartz로 스케줄링하려 했지만 실행 여부가 이원화되어 동기화 비용이 지속적으로 발생할 것을 우려해 Spring 스케줄러의 DB 폴링으로 결정](https://github.com/byeongminbae/watchtower/issues/7)
- [sealed class로 계정별 발송 구현을 강제하려 했지만 JPA 프록시가 상속할 수 없어 Visitor 패턴으로 결정](backend/src/main/kotlin/kr/byeongmin/watchtower/domain/auth/entity/SocialAccount.kt)
- [백엔드가 크롤러를 HTTP로 부르려 했지만 요청 영속화와 크롤러를 완전히 격리하기 위해 요청과 결과를 큐로 주고받기로 결정](https://github.com/byeongminbae/watchtower/issues/8)
- [JWT로 인증하려 했지만 서버 한 대에서는 이점이 작고 강제 만료를 바로 반영하기 어려워 세션으로 결정](https://github.com/byeongminbae/watchtower/issues/47)
- [요청마다 필터에서 회원 상태를 조회하려 했지만 세션을 고른 이유와 맞지 않아 상태가 바뀔 때 그 회원의 세션을 무효화하기로 결정](https://github.com/byeongminbae/watchtower/issues/91)
- [네이버 로그인 뒤 웹훅 URL을 입력받아 알림을 보내려 했지만 입력이 번거로워 Discord 로그인과 봇 DM으로 통합하기로 결정](https://github.com/byeongminbae/watchtower/issues/61#issuecomment-7044119709)
- [HTML을 저장하려 했지만 요청마다 바뀌는 추적 속성 때문에 오탐과 용량이 폭증해 렌더링된 텍스트만 저장하기로 결정](https://github.com/byeongminbae/watchtower/issues/7#issuecomment-6648495754)
- [크롤링 결과가 올 때까지 기다리려 했지만 DLQ로 간 요청 때문에 타워가 멈춰 10분 기한 뒤 ERROR로 전환하기로 결정](https://github.com/byeongminbae/watchtower/pull/93)
- [코드 규칙을 AGENTS.md 글로 지키게 하려 했지만 사람도 에이전트도 놓쳐서 lint와 CI로 강제하기로 결정](https://github.com/byeongminbae/watchtower/issues/75)

## Codex 리뷰를 직접 검토한 기록

모든 PR에 Codex 리뷰를 붙이지만 리뷰마다 수용할지는 직접 판단했습니다

- [nullable VO가 박싱돼 JDBC 매핑이 실패한다는 지적을 디컴파일과 실험으로 반박 (PR #116)](https://github.com/byeongminbae/watchtower/issues/102#issuecomment-7448439118)
- [`prompt=none`이면 신규 사용자도 동의 화면을 못 본다는 지적을 Discord 문서와 dev 확인으로 반박 (PR #85)](https://github.com/byeongminbae/watchtower/pull/85#discussion_r4739400134)
- [4,000자 넘는 diff를 버린다는 지적에 비용 때문에 자르기는 유지하고 생략 표식을 넣는 것으로 절충 (PR #90)](https://github.com/byeongminbae/watchtower/pull/90#discussion_r4770757715)
- [배포 중 이전 버전이 잘못된 타워를 저장할 수 있다는 지적을 30초 창과 영향 범위를 따져 배포 뒤 정리 쿼리로 대응 (PR #98)](https://github.com/byeongminbae/watchtower/pull/98#discussion_r4788396454)

## 배포

처음에는 가장 익숙한 AWS에서 ECR, ECS, t3.medium(프론트/백 dev/prod), t3.nano(DB), ALB로 무중단 배포를 만들었습니다.  
그런데 월 $70 가까운 고정비가 나왔고 ALB를 Caddy로 바꿔도 공인 IPv4 비용 등으로 여전히 월 $50이 나왔습니다.  
수익 모델이 없는 서비스가 감당하기 어려운 금액이라 고사양의 ARM 인스턴스를 Always Free로 주는 OCI로 옮겼습니다.  
옮기면서 ECR은 GHCR로, Parameter Store는 OCI Vault로 바꾸고 이미지를 arm64로 빌드하게 했습니다.  
ECS가 맡던 무중단 배포는 nginx 스위칭 스크립트를 직접 짜지 않고 Dokku로 대체했습니다.  
직접 짠 스크립트보다 검증된 도구가 유지보수에 낫다고 판단했습니다. 지금은 도메인 값을 빼면 **월 비용이 $0**입니다.

| OCI 월별 비용 (2026년 10월부터)                                                                                 | 운영 중인 ARM 인스턴스 세 대                                                                                           |
|-----------------------------------------------------------------------------------------------------------------|------------------------------------------------------------------------------------------------------------------------|
| <img alt="2026년 10월부터 12월까지 월별 비용이 모두 0원인 OCI 비용 분석 화면" src="docs/images/oci-cost.png" /> | <img alt="앱, DB, 크롤러 A1 인스턴스 세 대가 각각 1 OCPU, 6GB로 실행 중인 화면" src="docs/images/oci-instances.png" /> |

GitHub Actions에서 서비스와 환경을 골라 수동으로 실행합니다.

1. ARM 러너에서 arm64 이미지를 빌드합니다.
2. 빌드한 컨테이너를 띄워 헬스 체크를 통과해야 GHCR에 푸시합니다.
3. SSH를 늘 열어 두지 않으려고 배포하는 동안에만 NSG에 러너 IP를 허용합니다.
4. Dokku가 `git:from-image`로 새 컨테이너를 띄우고 헬스 체크를 통과하면 트래픽을 넘깁니다.
5. 러너 IP 규칙은 배포가 실패해도 지웁니다.

backend, frontend는 dev와 prod를 나눠 배포하고 crawler는 두 환경이 함께 씁니다.

## 문서

- **초기 설계** (ERD, API 명세, 요구사항 정의): [Wiki](https://github.com/byeongminbae/watchtower/wiki). 프로젝트 초기에 쓴 설계라 지금 구현과 다른
  부분이 있습니다.
- **진행 상황**: [Projects 칸반](https://github.com/users/byeongminbae/projects/6)
