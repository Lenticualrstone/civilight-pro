# core:link — QR 무선 연결(휴대폰 쪽 연결 층)

패키지 `app.civilight.pro.core.link`. 웹이 띄운 QR(`CVL1.<방>.<비밀>`)로 웹과 휴대폰을 잇는다. **앱 자료형을 모른다** — 다른 core 모듈에 기대지 않는다(파일 경로 · 바이트만 다룬다).

- 규약: artifact 저장소 `research/qr-wireless-edit.md` 6절. 웹 쪽 기준 구현은 앱 저장소 브랜치 `claude/qr-wireless-web`의 `web/src/wasmJsMain/resources/link.js`(휴대폰 역할 시험 페이지 `web/tools/phone-sim.html`).
- 지금 단계: 7절 1번 **「연결만 해 보기」** + 3번 **「파일 연결」**(서재 보내기 · 웹이 고친 것 저장). 휴대폰 읽기 전용 잠금 · 기밀 서고 · 정식 화면 · 포그라운드 서비스는 아직 없다.
- **실기기에서 아직 확인하지 않았다.** 단위 테스트는 암호 · MQTT 바이트가 웹과 같다는 것, 경로 규칙 · 저장 폴더 · 나누기/잇기까지만 증명한다.

## 공개 API

| 이름 | 하는 일 |
| --- | --- |
| `PhoneLink(context, files = null)` | 휴대폰 쪽 연결. `connect(코드 글, 기기 이름, confirm, keep)` · `accept(keep)` · `connectKept(id, 기기 이름)` · `forget(id)` · `cancel()`(= `decline()` = `disconnect()`) · `release()` · `openVault()` · `closeVault(이유)`(기밀 서고, 7절 5번). `files`가 없으면 연결 시험만. 어디서 불러도 기다리지 않는다 |
| `LinkFiles` | 앱이 채우는 파일 창구: `list()` · `hiddenIds()` · `write(경로, 바이트?)`(null = 지움, 원자적, 실패하면 던짐) |
| `FolderLinkFiles(filesDir, hidden)` | 저장 폴더를 그대로 쓰는 구현. `projects/` · `notes/` · `themes/`만, 점으로 시작하는 임시 파일은 뺌, 쓸 때 실제 경로가 폴더 안인지 한 번 더 |
| `LinkPaths` | 순수 규칙: `isSafe`(`..` · `.` · 절대 경로 · 빈 칸 · `\` · 널 거절) · `phoneOnly`(`settings.json` · `web-link/`) · `inHidden`(`projects/<id>/`) · `sendable` · `vaultSendable`(가린 프로젝트 폴더만) · `refuse(경로, 가린 id, vaultOpen)`(→ `path` · `locked`) |
| `PhoneLink.status: StateFlow<LinkStatus>` | 단계(`LinkPhase`) · 까닭(`fail: LinkFail?`, Failed · Lost에서만) · 브라우저 이름 · 연결 방법(`via: LinkVia?`) · 확인을 기다리는 끝 시각(`confirmUntil`) · 기밀 서고 · 개발 화면용 값(중계 수 · 후보 종류 · 왕복 시간). 화면 글은 앱이 만든다 |
| `PhoneLink.kept: StateFlow<List<KeptBrowser>>` | 「이 컴퓨터 기억」으로 남긴 컴퓨터(`id` · `name` · `lastUsed`, 최근 것부터). 아래 「이 컴퓨터 기억」 |
| `PhoneLink.log: StateFlow<List<String>>` | 개발 화면용 기록. Logcat 태그 `CivLink`에도 같은 줄. 비밀 · SDP 원문은 남기지 않는다. 진단 줄(내 후보 · 후보 오류 · 이 기기 망 목록)에는 주소가 들어간다 — 디버그 빌드 전용 |
| `LinkCode.parse(글)` | QR 글 검사. 방 12바이트 · 비밀 16바이트가 아니면 null |

## 안쪽(internal)

| 파일 | 내용 |
| --- | --- |
| `NoteCrypto.kt` | HKDF-SHA256(비밀, salt = 방, info = `civilight-link-v1`) → AES-256-GCM. 쪽지 = IV(12) ‖ 암호문. `javax.crypto`만 |
| `Mqtt.kt` | 최소 MQTT 3.1.1(QoS 0) 패킷 + OkHttp 웹소켓(하위 규약 `mqtt`). 20초마다 PINGREQ |
| `RelayRoom.kt` | 공개 중계 둘(`broker.emqx.io:8084` · `broker.hivemq.com:8884`)에 함께 붙고, 쪽지를 봉해 보내고 연다. 내 것 · 겹친 것 · 2분 넘은 것은 버림 |
| `WebRtcPeer.kt` | offer → answer(ICE 다 모은 뒤, 최대 2.5초), 웹이 만든 데이터 채널 `civ`를 받음. STUN `stun.l.google.com:19302` |
| `Chunks.kt` | 큰 내용 48,000자 나누기(`chunked`, 마지막만 `more:false` · 작으면 `more` 없음) · 잇기(`Reassembler`, 열쇠 = `t` + `s` 또는 `p`) — 웹 `sendBig` · `wrapChannel`과 같게 |
| `LinkFiles.kt` | `LinkFiles` · `LinkPaths` · `FolderLinkFiles` |
| `LinkStatus.kt` | `LinkStatus` · `LinkPhase` · `LinkFail` · `LinkVia` |
| `Kept.kt` | `KeptBrowser` · 장부 `KeptBook`(순수한 값: 더하기 · 쓴 때 · 지우기 · 30일 · 읽고 쓰기) |
| `LinkMachine.kt` | 단계가 바뀌는 규칙과 시간 제한만 모은 순수한 상태 기계 `reduce(상태, 일어난 일, 지금)` → 다음 상태 + 할 일. WebRTC · 소켓 · 안드로이드를 모른다 |
| `PhoneLink.kt` | 상태 기계가 시킨 일을 함 · 생존 확인(4초 ping, 15초 무응답이면 끊김) · 서재 보내기 · put/del 저장. 시도 하나에 딸린 것(코루틴 · 중계 · 피어)은 `Attempt`에 모아 한꺼번에 닫는다 |
| `LinkPorts.kt` · `LinkPortsAndroid.kt` | `PhoneLink`가 바깥(안드로이드 · WebRTC · 소켓 · Logcat)에 기대는 것만 모은 문과 휴대폰용 구현. 시험은 가짜를 넣어 진짜 `PhoneLink`를 돌린다 |

## 흐름

1. 중계 둘에 붙음(8초 제한, 하나만 붙어도 됨) → `{t:"join", peer, device}`를 2초마다(30초까지).
2. 웹 `{t:"offer", to: peer, sdp}` → `{t:"answer", peer, sdp}`.
   - `confirm`이면 offer 뒤 `Confirming`에서 최대 55초 기다린다(answer는 미리 만들어 두고 보내지 않는다). `accept()` 뒤 30초 안에 채널이 안 열리면 실패.
3. 채널 `civ`가 열리면 중계를 끊고 `{t:"hello", device}`. 확인 없이 잇는 길(연결 시험)은 중계에 붙은 때부터 50초 안에 안 열리면 실패.
4. 파일이 있으면(`files`):
   - 웹 `ready` → `{t:"file", p, b}` 여러 개 → `{t:"snapEnd"}`. `settings.json` · `web-link/` · 가린 프로젝트 폴더는 뺀다.
   - 웹 `{t:"put"|"del", s, p, b?}` → `LinkPaths.refuse` → 저장한 **뒤에** `{t:"ack", s}`, 아니면 `{t:"nak", s, why}`. `why`: `path`(나쁜 경로 · 받지 않는 폴더) · `locked`(휴대폰 전용 · 기밀 서고가 잠긴 동안의 가린 프로젝트) · `data`(내용이 base64가 아님) · `write`(저장 실패).
   - 쓰기와 서재 보내기는 `Mutex` 하나로 온 순서대로 하나씩(같은 파일 put → del이 뒤바뀌지 않게). 보낼 칸(`bufferedAmount`)이 1MB 넘게 밀리면 20ms씩 쉰다.
   - 기밀 서고(7절 5번, 웹 link.js · phone-sim과 같게): 휴대폰에서 인증 → `openVault()` → `{t:"vaultOpen", ids}` → 가린 프로젝트 파일 `{t:"file", p, b, v:1}` … → `{t:"vaultEnd"}`. 다 보낸 뒤부터 가린 프로젝트의 put · del을 받는다. 다시 잠그기 = `{t:"vaultClose"}`: 휴대폰의 `closeVault`(화면 꺼짐 · 「잠그기」), 웹의 `{t:"vaultLock"}`(웹이 5분 입력이 없으면 스스로 보냄), 끊김(보내지 않고 잠김). 보내는 중에 잠그라는 말이 오면 다 보낸 뒤 바로 닫는다.
5. 파일이 없으면 연결 시험: `ready`에는 빈 서재, `put` · `del`은 `{t:"nak", s, why:"test"}`.

## 이 컴퓨터 기억(1.0)

다음부터 스캔 없이 잇는 길. 처음에는 꺼져 있고 휴대폰에서 켰을 때만 남긴다(`accept(keep = true)`, 확인 판이 없으면 `connect(keep = true)`).

1. `hello` 뒤 휴대폰 → 웹 `{t:"keep", me, r, k}`: `me` = 이 휴대폰의 무작위 이름, `r` · `k` = 새 방 · 새 비밀(QR과 같은 꼴, 같은 암호). 기억한 컴퓨터로 이은 때는 늘 보내 이을 때마다 바꾼다.
2. 웹이 적은 **뒤에** 웹 → 휴대폰 `{t:"kept", me, r}`: `me` = 그 브라우저의 무작위 이름(= `KeptBrowser.id`). 휴대폰은 이 답을 받아 디스크에 적은 뒤에야 제 열쇠를 바꾼다. 답이 없으면 앞의 것 그대로(처음이면 기억하지 않음).
3. 양쪽 `{t:"forget"}`: 이어진 동안 한쪽에서 지움. 연결은 그대로.

- 휴대폰은 열쇠를 하나만 쥐고, 웹은 휴대폰이 아직 쥐고 있을 수 있는 앞의 것까지 함께 기다리다 어느 방으로 들어왔는지 보고 나머지를 버린다. 그래서 어느 쪽지에서 끊겨도 어긋나지 않는다.
- `connectKept`는 그 방으로 바로 두드린다(확인 판 없음). 컴퓨터에 웹이 열려 있지 않거나 웹에서 지웠으면 `Failed` · `NotFound`에 `status.kept` = 그 `id`.
- 옛 판(0.5 앱 · 옛 웹)은 모르는 쪽지를 버리므로 답이 오지 않고, 기억 없이 스캔으로 이어진다.
- 떨어져 있을 때 한쪽에서만 지우면 다른 쪽은 모른다. 웹은 지울 때 제 이름도 버리므로, 그 뒤 다시 스캔하면 새 컴퓨터로 적히고 휴대폰 목록에 앞의 줄이 남는다(사람이 지우거나 30일 뒤 사라진다).
- 적는 곳은 `noBackupFilesDir/web-link/kept.json`(백업 · 기기 옮기기에서 저절로 빠짐, 웹에 보내는 저장 폴더 밖). 30일 안 쓰면 지운다. 비밀은 기록에 남기지 않는다.

## 그만두기와 까닭

- `cancel()`은 어느 단계에서든 곧바로 `Idle`. 중계에 붙는 중이면 말없이 끊고, 두드린(join) 뒤면 `{t:"decline", peer}`(웹이 처음 온 join에 묶여 있으므로), 열린 뒤면 `{t:"bye"}`를 보낸다. 보낼 틈(300ms · 100ms)은 떼어 낸 소켓 · 피어에만 두므로 바로 다시 `connect`해도 된다. `Failed` · `Lost`에서는 「닫기」.
- `release()`는 `cancel()`과 같게 접되, 인사가 나갈 틈이 끝난 뒤에 소켓 풀 · `civ-link` 스레드를 놓는다. 그 뒤의 누름은 무시한다.
- 0.5.0.0과 쪽지 모양은 같다. 다른 것은 셋이고 배포된 웹이 모두 받는다: 두드린 뒤 그만두는 길(찾는 중 · `disconnect()` · 확인 없는 길 · 다른 QR 찍기 포함)이 모두 `decline`을 보냄, 편집 중에 다른 QR을 찍거나 `release()`해도 `bye`를 보냄, 늦게 확인해도 그때부터 30초를 다 줌(예전에는 중계에 붙은 지 50초에 끊음).
- 시도마다 번호가 달라, 취소한 뒤 늦게 온 offer · 채널 열림 · 시간 초과는 버려진다. 같은 QR을 두 번 찍으면 두 번째는 무시한다.
- `LinkFail`: 연결 QR이 아님 `OtherQr` · 중계에 못 붙거나 30초가 지났는데 휴대폰에 인터넷이 없음 `NoInternet` · 인터넷은 있는데 30초 동안 답이 없음 `NotFound` · 확인 55초 지남 `ConfirmTimeout` · 채널이 열리지 않음, 인터넷은 되는데 중계만 안 됨 `ConnectFailed` · 열렸다가 끊김 `Lost`. `Declined`는 웹이 거절을 알리는 쪽지가 생기면 쓴다(지금은 나오지 않음).
- 파일 하나를 쓰는 사이에 끊으면 다 쓴 뒤에 끊는다(휴대폰의 읽기 전용이 풀린 뒤에 파일이 바뀌지 않게).

## 권한

이 모듈 매니페스트가 `INTERNET` · `ACCESS_NETWORK_STATE`를 선언한다(앱의 첫 인터넷 권한). 지금은 앱이 `debugImplementation`으로만 쓰므로 **디버그 빌드에만** 들어가고 릴리스 매니페스트에는 없다. 정식 화면을 붙일 때 `implementation`으로 바꾸면 릴리스에도 들어간다.

## 넣은 라이브러리

- WebRTC: `io.github.webrtc-sdk:android` 150.7871.10(BSD-3) — 고른 이유 · 크기는 artifact 저장소 `research/webrtc-android-library.md`.
- 웹소켓: OkHttp 5.5.1(Apache-2.0).

## 개발 화면

디버그 빌드의 「연결 시험」(`app/src/debug` `LinkLabActivity`). 런처에는 없고 adb로 연다. 연결은 앱에 하나인 `WebLink`(`app/src/debug/.../weblink/`)가 갖고 있어 이 화면을 닫아도 이어진다. `FolderLinkFiles(filesDir) { 앱 설정의 hiddenProjects }`로 이 디버그 앱의 서재를 웹과 잇는다(디버그 앱은 저장 폴더가 정식 앱과 따로).

7절 4번(읽기만 잠금): 데이터 채널이 열리면 `WebLink`가 `core:data`의 `WebEditLock.begin()`을, 끊기면 `end()`를 부른다. 앱 화면(Root)이 화면을 한 번 내렸다(쓰던 글 저장) 잠금을 옮기고 다시 그리며, 디버그 빌드는 그 위에 「웹에서 고치는 중」 안내를 띄운다. 웹이 저장하면 0.8초 뒤 열린 화면이 디스크에서 다시 읽는다. 릴리스 빌드는 같은 이름의 빈 연결 고리(`app/src/release/.../WebLinkHooks.kt`)라 잠금이 걸릴 일이 없다.
`LinkStatus.browser`: 웹이 `offer`에 `device`(예: 「Chrome · macOS」)를 붙이면 그대로 쓴다. 지금 웹은 보내지 않아 「웹 브라우저」로 보인다.

```
adb shell am start -n app.civilight.pro.debug/app.civilight.pro.linklab.LinkLabActivity --es code 'CVL1.…' --ez auto true
```

## 진단(2026-12-12, 폴드8에서 ICE 후보 0개)

- WebRTC 네이티브 로그를 Logcat으로(`Logging.enableLogToDebugOutput(LS_INFO)`, 팩토리를 만들 때).
- ICE 모으기 상태 · 신호 상태 · ICE 연결 상태 · 내 후보(`onIceCandidate`) · 후보 오류(`onIceCandidateError`: 주소 · 포트 · 코드 · 글 · url) · 후보 빠짐을 기록 · Logcat(`CivLink`)에. 시간은 PeerConnection을 만든 때부터.
- offer를 받을 때 Java 쪽이 보는 망(`NetworkInterface` · ConnectivityManager LinkProperties)을 한 줄씩 — 둘 다 망이 보이는데 후보가 0개면 시점 문제, Java도 비면 OS가 망 찾기를 막는 쪽.
- 보기: `adb logcat -s CivLink` · 네이티브 줄은 `adb logcat | grep -iE 'network|port|candidate|ifaddrs'`.
- 대응(추정 원인 — 안드로이드가 WebRTC에 망 목록을 늦게 넘겨 첫 모으기가 「망 없음」으로 바로 끝남. 확인 전):
  - `GATHER_CONTINUALLY`: 늦게 온 망에서도 후보를 모은다.
  - 미리 데우기(`WarmUp`): 연결을 시작하자마자 버릴 PeerConnection으로 모으기를 한 번 돌려 망 관리자(팩토리 공용)를 깨워 둔다. 진짜 피어가 열리거나 시도를 접으면 닫는다.
  - answer 전에 바로 온 「다 모음」을 믿지 않고 srflx가 오거나 · 「다 모음」+후보 있음 · 첫 후보 뒤 2.5초까지 기다린다(최대 6초). 기록에 「answer에 담는 후보 n개」.
  - 기록에서 「미리 데우기 후보」가 나오는데 진짜 피어 후보도 생기면 시점 문제가 맞다. 「Java 인터페이스」 · 「ConnectivityManager 망」이 비어 있거나 미리 데우기도 후보 0개면 OS가 망 찾기를 막는 쪽이라 다른 길(망 찾기 끄고 기본 경로만 쓰기 등)이 필요하다.

## 테스트

`./gradlew :core:link:testDebugUnitTest` — `LinkProtocolTest`: 예시 코드의 열쇠 · 봉한 쪽지가 웹(Node 22 Web Crypto로 link.js와 같은 호출)과 바이트까지 같은지, HKDF RFC 5869 예시, MQTT 패킷 · 조각 잇기, SDP 후보 세기. `LinkFilesTest`: 경로 규칙, 폴더 목록(앱 폴더만 · 임시 파일 뺌) · 원자적 쓰기 · 지우기 · 나쁜 경로와 폴더 밖 링크 거절, 나누기 ↔ 잇기 왕복. `LinkMachineTest`: 정상 흐름, 단계마다 취소, 취소 뒤 늦은 소식, 바로 다시 연결, 두 번 누름, 까닭 가르기, 확인 시간 초과, 끊김 뒤 다시 연결. `PhoneLinkTest`: 가짜 중계 · 피어 · 파일로 진짜 `PhoneLink`를 돌려 닫는 순서(인사 → 틈 → 닫기), 취소 뒤 늦은 소식, 파일 쓰는 중 끊기, `release` 뒤 스레드. `KeptTest`: 답을 받아야 적는지 · 이을 때마다 바뀌는지 · 답을 잃거나 디스크가 꽉 찼을 때 앞의 열쇠로 다시 이어지는지 · 옛 웹(답 없음) · 지우기 · 30일 · 기록에 비밀이 없는지. `RelayCloseTest`: 이 기계 안의 가짜 중계로 붙는 도중(악수 전 · 웹소켓만 열리고 CONNACK 전) · 코루틴 취소 때 소켓이 닫히는지, `decline`이 닫히기 전에 닿는지.
