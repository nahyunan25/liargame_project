# 라이어 게임
친구들과 브라우저에서 즐길 수 있는 3~10인용 실시간 라이어 게임입니다. 오프라인에서 즐기던 라이어 게임을 장소에 구애받지 않고 함께 플레이할 수 있도록 만들었습니다. 서버가 역할과 제시어를 배정하고 발언과 투표를 진행하므로, 별도의 진행자 없이 모두가 플레이어로 참여할 수 있습니다.

[웹에서 플레이하기](https://liargameproject-production.up.railway.app/lobby.html) · [웹 버전 소스 코드](https://github.com/nahyunan25/liargame_project/tree/SpringMain)

## 플레이 방법

로비에서 방을 만들거나 제목으로 기존 방을 검색해 참여할 수 있습니다. 방을 만들 때는 게임 모드, 제시어 난이도, 최대 인원, 공개 여부를 설정합니다. 비공개방은 비밀번호를 입력해야 입장할 수 있습니다. 대기실에서는 참가자 목록을 확인하고 실시간으로 채팅할 수 있으며, 3명 이상 모이면 방장이 게임을 시작할 수 있습니다.

게임이 시작되면 모든 참가자에게 공통 카테고리가 공개됩니다. 라이어 모드에서는 시민에게만 제시어가 주어집니다. 바보 모드에서는 라이어도 같은 카테고리의 다른 제시어를 받습니다. 라이어가 두 명이면 두 사람에게 같은 제시어가 배정됩니다.

참가자는 순서대로 30초 안에 제시어를 설명합니다. 모든 참가자의 차례가 끝나면 라이어로 의심되는 사람에게 투표합니다. 최다 득표자가 시민이면 탈락하고, 라이어면 시민의 제시어를 맞힐 기회를 얻습니다. 최다 득표자가 여러 명이면 탈락자 없이 다음 라운드로 넘어갑니다. 참가자가 3-6명이면 라이어 1명으로 최대 2라운드, 7-10명이면 라이어 2명으로 최대 4라운드를 진행합니다.

라이어가 시민의 제시어를 맞히거나 최대 라운드까지 살아남으면 라이어가 승리합니다. 살아 있는 시민 수가 라이어 수 이하가 되어도 라이어가 승리합니다. 시민은 라이어를 모두 찾아내고 라이어의 정답 추측을 막으면 승리합니다. 탈락자는 이후 게임을 관전할 수 있으며, 게임이 끝나면 같은 방의 대기실이나 로비로 돌아갈 수 있습니다.

## 기술 스택과 브랜치

[`main`](https://github.com/nahyunan25/liargame_project/tree/main)은 Java 21과 TCP Socket으로 구현한 초기 버전입니다. 멀티스레드로 클라이언트 연결을 처리하고, JDBC를 통해 MariaDB에 방과 제시어 정보를 저장했습니다.

[`SpringMain`](https://github.com/nahyunan25/liargame_project/tree/SpringMain)은 Java 17, Spring Boot, Gradle을 사용한 웹 버전입니다. 화면은 HTML, CSS, JavaScript로 구현했습니다. 방 생성과 입장에는 REST API를 사용했고, 로비와 대기실의 실시간 갱신에는 STOMP, 게임 진행에는 WebSocket을 사용했습니다. 웹 버전은 Railway에 배포했습니다.

## 개발 과정

11월 4일부터 12월 2일까지 아홉 차례 회의를 진행했습니다. 초반에는 방 입장부터 결과 확인까지의 흐름을 정리하고, 기능별로 클래스의 책임을 나눴습니다. 그다음 Java Socket으로 방 생성과 입장, 채팅, 역할 배정, 투표를 구현하고 방 정보와 제시어를 데이터베이스에 연결했습니다.

11월 25일부터는 브라우저에서 바로 접속할 수 있도록 Spring Boot로 전환했습니다. 기존 게임 규칙을 재사용하면서 HTTP 요청과 실시간 메시지 처리 구조를 구성했습니다. 웹 화면, WebSocket 연결, 컨트롤러 초안 작성에는 AI를 활용했고, 팀에서 코드를 검토하고 실행하며 기존 게임 로직과 연결했습니다. 마지막에는 여러 명이 동시에 접속해 방에 입장하고, 발언과 투표를 거쳐 결과를 확인하는 전체 흐름을 테스트했습니다.

## 트러블슈팅

### GameManager의 책임 분리

초기에는 `GameManager`가 게임 진행, 라이어의 제시어 추측, 메시지 전송을 모두 처리했습니다. 기능이 늘면서 한 클래스를 수정할 때 확인해야 할 범위가 커졌습니다. 제시어 추측은 `LiarManager`, 메시지 전송은 `GameMessenger`로 옮기고, `GameManager`는 게임 단계 전환과 진행을 맡도록 정리했습니다.

### 여러 게임방의 상태 관리

Java Socket 버전에서는 방마다 `GameManager`를 생성했습니다. Spring Boot로 전환하면서 여러 방의 요청이 같은 서비스 인스턴스로 들어오게 되었고, 투표 기록을 서비스의 필드에 두면 서로 다른 방이 같은 기록을 사용하게 될 수 있었습니다. 투표 내역과 라이어 목록은 각 방의 `Game` 객체에 저장하고, 서비스는 요청에 해당하는 게임의 상태를 조회하거나 갱신하도록 구성했습니다.

### WebSocket 설정의 순환 의존성

게임 화면과 로비·대기실의 실시간 연결을 설정하는 과정에서 빈 사이에 순환 의존성이 생겨 서버가 시작되지 않았습니다. 게임 화면의 WebSocket 연결은 `WebSocketConfig`, 로비와 대기실의 STOMP 연결은 `StompConfig`에서 담당하도록 분리했습니다.

## 로컬에서 실행하기

Git, JDK 17, MariaDB가 필요합니다. 저장소를 내려받은 뒤 웹 버전 브랜치로 전환합니다.

```bash
git clone https://github.com/nahyunan25/liargame_project.git
cd liargame_project
git switch SpringMain
```

MariaDB에서 [`main` 브랜치의 초기화 SQL](https://github.com/nahyunan25/liargame_project/blob/main/sql/liargame_project_db.sql)을 실행합니다. 이 SQL에는 `liargame` 데이터베이스와 방·제시어 관련 테이블, 초기 제시어 데이터가 들어 있습니다.

`src/main/resources/application-local.properties` 파일을 만들고 로컬 DB 접속 정보를 입력합니다. 이 파일은 `.gitignore`에 등록되어 있습니다.

```properties
spring.datasource.url=jdbc:mariadb://localhost:3306/liargame
spring.datasource.username=YOUR_DB_USERNAME
spring.datasource.password=YOUR_DB_PASSWORD
```

프로젝트 루트에서 Windows PowerShell은 `.\gradlew.bat bootRun`, macOS와 Linux는 `bash gradlew bootRun`을 실행합니다. 서버가 시작되면 [로컬 로비](http://localhost:8080/lobby.html)에 접속합니다.

## 팀원과 협업 방식

박연지, 안나현, 양소은, 장연우가 함께 개발했습니다. 팀원 모두가 기획부터 설계, 구현, 테스트까지 전 과정에 참여했고, 단계마다 필요한 작업을 나누어 맡았습니다. 수정 범위가 겹치는 작업은 작업 시간대를 나누어 진행하고, 코드를 합칠 때는 함께 리뷰하며 클래스와 기능이 연결되는 지점을 확인했습니다.

팀원별 개발 기록은 아래에서 확인할 수 있습니다.

- 박연지 [Java II 프로젝트 기록](https://app.notion.com/p/Java-2-42bac87ea6ca808ca3f0e62168098a82?source=copy_link)
- 안나현 [프로젝트 기록](https://app.notion.com/p/42aa7cd3eb3380cda45cc807e878ff0c)
- 양소은 [프로젝트 기록](https://mimi9166.tistory.com/28)
- 장연우 [개발 기록 1](https://yanggang82.tistory.com/14) · [개발 기록 2](https://yanggang82.tistory.com/15)

## 향후 개선

현재 제시어 필터는 채팅에 제시어 문자열이 포함되어 있는지 검사합니다. 그래서 제시어가 ‘배’일 때 ‘배고프다’까지 차단되거나, ‘사과’를 ‘사 과’로 쓰면 통과하는 문제가 있습니다. 제시어가 독립된 단어로 쓰였는지, 조사가 붙었는지, 제시어 안에 공백을 넣었는지를 고려하는 기준을 마련했으며 코드 반영은 후속 과제로 남겼습니다.

새로고침이나 일시적인 연결 끊김 이후에도 게임에 복귀할 수 있도록 재접속 처리를 보완하고자 합니다. 또 인원이 부족할 때 함께 플레이할 수 있는 봇과, 탈락한 참가자끼리만 대화할 수 있는 관전자 채팅을 추가할 계획입니다.
