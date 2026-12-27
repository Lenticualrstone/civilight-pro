# core:check

웹 흉내(`:core:jvm`)와 앱에서 옮겨 온 셈 코드를 node에서 돌려 보는 모듈. 웹 앱에는 들어가지 않는다.

- 돌리기: `./gradlew :core:check:wasmJsNodeDevelopmentRun`. 하나라도 틀리면 1로 끝난다.
- `ShimCases`: 흉내가 진짜 JVM과 같은지. 기대값은 JDK가 낸 것을 적었다(`JdkSample` = JDK가 쓴 zip).
- `UnsentCases`: 웹 앱의 「닿지 않은 글」 셈(`web/src/unsent`). 마구 끊고 이어 보는 되풀이 시험, 장을 옮긴 블록이 보내는 어느 걸음에서 끊겨도 휴대폰에 남는지 보는 시험이 들어 있다.
- `KeptCases`: 「이 컴퓨터 기억」의 웹 쪽 장부(`Kept.kt`). 쪽지를 아무 데서나 잃어도 휴대폰의 열쇠를 웹이 늘 아는지 되풀이해 본다.
- `src/app/<모듈>`: 앱의 `src/test/kotlin`을 `tools/sync-app.py`가 옮긴 것(model · format · plugin · data). 바뀌는 것은 import 줄뿐이다. 앱 쪽에 웹에서 못 쓰는 것이 남은 모듈의 시험은 옮기지 않는다.
- 시험이 모듈 안쪽(internal)을 보므로 모듈을 물리지 않고 소스를 함께 짓는다.
- `Asserts`: kotlin.test 가운데 쓰는 이름만. `org.junit.Assume`도 흉내.
- `Blocking`: 웹에는 `runBlocking`이 없다. 코루틴이 다음 일을 맡기는 자리(`process.nextTick` · `setTimeout`)를 가로채 서 있는 동안 돌린다. 시험의 몸은 제 줄(`Here`)에서 돌아, 그 안에서 `runBlocking`을 또 불러도 멈추지 않는다. 그래서 줄이 여럿일 때만 나는 겹침(진짜 동시 실행)은 여기서 드러나지 않는다 — 그것은 앱의 JVM 시험이 본다.
- 시험이 읽는 자료(`src/test/resources`)는 동기화가 `AppResources.kt`에 글로 넣고, `javaClass.getResource(…)`는 `resource(…)`로 바뀐다.
- 저장소의 진짜 파일(`src/main/…`)을 읽는 시험은 스크립트가 스스로 뺀다(`REAL_DISK`).
