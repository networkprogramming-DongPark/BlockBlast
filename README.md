# 🧩 BlockBlast Duo

> Java 소켓 프로그래밍으로 만든 2인 실시간 대전 블록 퍼즐 게임<br>
> 2026-2학기 한성대학교 네트워크 프로그래밍 텀프로젝트 · 팀 **동박** · 2026.11 – 2026.12

---

<p align="center">
  <img width="800" src="./docs/images/game.png" alt="게임 화면">
</p>

---

### 🎥 시연 영상

<a href="./docs/video/demo.mp4">
  <img width="480" src="./docs/images/video-thumbnail.jpg" alt="BlockBlast Duo 시연 영상">
</a>

[▶️ 시연 영상 보기 (5분 44초)](./docs/video/demo.mp4)

---

## 📋 작품 설명

### 💬 개발 개요
#### 1. 게임 소개

&nbsp;&nbsp;두 사람이 네트워크로 연결되어 각자의 8×8 보드에 블록을 놓으며 점수를 겨룬다. 블록 3개를 받아 끌어다 놓고, 가로·세로 한 줄을 채우면 그 줄이 지워지며 점수를 얻는다. 제한 시간(기본 5분)이 끝났을 때 점수가 높은 사람이 이기고, 그 전에 남은 블록을 놓을 곳이 없어지면 바로 진다.

* **실시간 동기화** — 내가 놓은 블록과 점수가 상대 화면의 '상대 보드'에 바로 보임
* **채팅** — 텍스트, 이모티콘 4종, 빠른 문구, 말풍선
* **대전 연출** — 콤보 보너스, 줄 삭제 효과, 점수 대결 막대, 역전·접전 표시
* **이어하기** — 게임 중에 나가도 같은 닉네임으로 돌아오면 보드·점수·남은 시간 유지
* **소리** — 음원 파일 없이 코드로 파형을 만든 효과음과 배경음악

<p align="center">
  <img width="600" src="./docs/images/main.png" alt="메인 화면">
</p>

#### 2. 개발 목표

> 서버가 게임 상태의 원본을 갖고 두 클라이언트를 동기화하는 실시간 대전 게임을, Java 표준 라이브러리만으로 구현하는 것을 목표로 한다.

---

### ⚙️ 개발 환경 설명
#### 1. 개발 환경

| 구분 | 내용 |
| --- | --- |
| 언어 | Java (JDK 17 이상) |
| GUI | Java Swing (Graphics2D) |
| 통신 | TCP `ServerSocket` / `Socket`, 포트 30000 |
| 입출력 | `BufferedReader` / `BufferedWriter`, UTF-8 |
| 동시성 | `Thread`, `ScheduledExecutorService`, `synchronized` |
| 도구 | IntelliJ IDEA, Git · GitHub, Wireshark |
| 외부 라이브러리 | 없음 |

#### 2. 시스템 구조

<p align="center">
  <img width="800" src="./docs/images/architecture.png" alt="BlockBlast Duo 시스템 구성도">
</p>

| 모듈 | 역할 |
| --- | --- |
| [`Common`](./Common) | 게임 규칙, 공용 모델, 메시지 형식 |
| [`Client`](./Client) | 화면, 입력, 서버 통신 |
| [`Server`](./Server) | 접속 관리, 판정, 게임 진행 |

- **서버가 게임 상태의 원본을 갖는다.** 클라이언트는 "여기에 놓겠다"고 요청만 하고 판정은 서버가 한다.
- **규칙은 `Common`에 한 번만 작성한다.** 서버와 클라이언트가 같은 데이터와 규칙을 본다.

#### 3. 통신 흐름

<p align="center">
  <img width="700" src="./docs/images/protocol-flow.png" alt="프로토콜 흐름도">
</p>

1) 클라이언트가 `JOIN`을 보내면 서버가 닉네임을 검사하고 `WELCOME`으로 번호(0, 1)를 알려줌
2) 두 명이 모이면 서버가 `START`와 `STATE`를 보내고 제한 시간 타이머를 예약
3) 블록을 놓으면 `PLACE` → 서버 판정 → `PLACED`(연출용)와 `STATE`(상태)를 두 명에게 전달
4) 시간이 끝나거나 놓을 곳이 없으면 `GAMEOVER`
5) 두 명 모두 `REMATCH`를 보내면 새 게임 시작

#### 4. 메시지 형식

한 줄이 메시지 하나이며 `종류|값1|값2` 형식이다. 닉네임과 채팅에 띄어쓰기를 쓸 수 있도록 `|`로 구분하고, 채팅 내용의 `|`는 값의 개수를 제한해 나누어 보존한다.

| 메시지 | 방향 | 형식 |
| --- | --- | --- |
| `JOIN` | C → S | `JOIN\|닉네임` |
| `WELCOME` | S → C | `WELCOME\|번호` |
| `START` | S → C | `START\|이름0\|이름1\|제한시간\|카운트다운` |
| `STATE` | S → C | `STATE\|점수0\|보드0\|블록0\|점수1\|보드1\|블록1` |
| `PLACE` | C → S | `PLACE\|블록칸\|행\|열` |
| `PLACED` | S → C | `PLACED\|번호\|점수\|콤보\|가로줄\|세로줄\|지운칸` |
| `CHAT` | C → S → C | `CHAT\|내용` → `CHAT\|이름\|내용` |
| `GAMEOVER` | S → C | `GAMEOVER\|승자\|사유\|점수0\|점수1` |
| `REMATCH` | C ↔ S | `REMATCH` → `REMATCH\|이름` |
| `LEAVE` / `REJOIN` | S → C | `LEAVE\|이름` / `REJOIN\|이름` |
| `REJECT` | S → C | `REJECT\|사유` |

---

### 🎮 게임 규칙

| 항목 | 내용 |
| --- | --- |
| 배치 점수 | 놓은 칸 수 × 10 |
| 줄 삭제 | (지운 줄 수)² × 100 — 1줄 100점, 2줄 400점, 3줄 900점 |
| 콤보 | 연속으로 지우면 (콤보 − 1) × 50점 추가 |
| 블록 지급 | 13종 중 지금 보드에 놓을 수 있는 모양만 골라 3개 |
| 종료 | 제한 시간 종료(점수 비교) 또는 놓을 곳 없음(즉시 패배) |

<p align="center">
  <img width="800" src="./docs/images/clear-effects.png" alt="지운 줄 수에 따른 연출">
</p>

<p align="center">
  <img width="600" src="./docs/images/countdown.png" alt="시작 카운트다운"><br>
  <img width="460" src="./docs/images/score-gauge.png" alt="점수 대결 막대와 역전 표시">
</p>

---

### 📝 개발 프로그램 설명
#### 1. 파일 구성

<details>
<summary><b>Common — 규칙 · 모델 · 프로토콜</b></summary><br>

- `GameRules` — 배치 판정, 줄 제거, 점수·콤보 계산, 블록 지급
- `Protocol` — 메시지 종류, encode / decode
- `Board` · `BlockShape` · `PlayerState` · `GameState` · `PlaceResult` — 공용 모델
- `GameConfig` — 보드 크기, 제한 시간, 포트
</details>

<details>
<summary><b>Server — 접속 · 게임 진행</b></summary><br>

- `ServerMain` — 진입점
- `GameServer` — 접속 수락, 입장·재접속·퇴장, 채팅 중계, 타이머
- `ClientHandler` — 플레이어별 수신 스레드
- `GameRoom` — 게임 상태 원본, 배치 판정, 승패
</details>

<details>
<summary><b>Client — 화면 · 통신</b></summary><br>

- `ClientMain` · `ClientApp` — 진입점, 화면 전환
- `ServerConnection` · `GameSession` — 수신 스레드, 메시지를 화면에 반영
- `BestRecords` — 닉네임별 최고 기록 저장
- `ui/GameFrame` · `ui/MainFrame` — 게임 화면, 메인 화면
- `ui/BlockDragHandler` · `ui/BoardPanel` — 블록 끌어 놓기, 보드 그리기
- `ui/ClearBanner` · `ui/CountdownOverlay` · `ui/ScoreGauge` · `ui/ResultOverlay` — 연출
- `ui/SoundManager` · `ui/BackgroundMusic` · `ui/EffectSounds` — 소리
</details>

#### 2. 주요 문제 해결

| 문제 | 해결 |
| --- | --- |
| 창을 닫으면 상대 화면이 그대로 남음 | 연결이 끊기면 `finally`에서 `leave()`를 호출해 상대에게 `LEAVE` 전송 |
| 채팅의 `\|`가 구분자와 겹침 | `decode(line, 3)`으로 나누는 개수 제한 |
| 화면에서만 카운트다운하면 그동안 배치가 처리됨 | 서버도 카운트다운 동안 배치를 거절하고 시간을 세지 않음 |
| 두 클라이언트가 동시에 최고 기록을 저장하면 한쪽이 사라짐 | 파일 잠금 후 임시 파일에 쓰고 교체 |
| 채팅창을 열면 상대 보드가 가려짐 | 창 크기는 두고 게임 화면을 줄여 배치 |

---

### 🚀 실행 방법

JDK 17 이상, 저장소 최상위 폴더에서 실행한다. (Git Bash 기준)

```bash
javac -encoding UTF-8 -d out $(find Common/src Client/src Server/src -name '*.java')
```

```bash
java -cp out blockmatch.server.ServerMain
```

터미널 두 개를 더 열어 클라이언트를 각각 실행한다.

```bash
java -cp out blockmatch.client.ClientMain 동오
```

```bash
java -cp out blockmatch.client.ClientMain 성훈
```

- 서버 인자: `[제한 시간(초)]` — 생략하면 300초
- 클라이언트 인자: `[닉네임] [서버 주소]` — 주소를 생략하면 `localhost`
- IntelliJ에서는 `ServerMain`을 실행한 뒤 `ClientMain`을 두 번 실행한다 (Allow multiple instances).

<details>
<summary><b>Wireshark로 통신 확인</b></summary><br>

1. `Adapter for loopback traffic capture` 선택 (서로 다른 PC라면 실제 네트워크 어댑터)
2. 디스플레이 필터에 `tcp.port == 30000` 입력
3. 서버와 클라이언트 두 개 실행
4. 패킷 우클릭 → Follow → TCP Stream, 인코딩 UTF-8
</details>

---

### 👥 역할 분담

| 이름 | 담당 |
| --- | --- |
| **정동오** | 서버 소켓·접속 관리, 프로토콜 정리, 채팅·이모티콘, 접속 종료·재접속 알림, 제한 시간, 블록 지급, 콤보, 효과음·배경음악, 줄 삭제 연출, 로고, 카운트다운, 점수 대결 막대, 말풍선 |
| **박성훈** | 클라이언트 소켓·화면 구조, 게임 보드, 블록 배치·점수 계산, 2인 동기화, 메인 화면, 다시 하기·결과 화면, 재접속 닉네임 제한, 최고 기록, 지워질 줄 미리 표시 |

설계, 프로토콜 정의, 통합 테스트, 오류 수정은 두 사람이 함께 했다.

---

### 📚 참고

- 설계 문서: [Common/docs/DESIGN.md](./Common/docs/DESIGN.md)
- 게임 규칙은 모바일 게임 'Block Blast'를 참고했으며, 코드와 화면·소리는 직접 만들었다.
