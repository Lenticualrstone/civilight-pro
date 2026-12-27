# core:jvm — JVM 흉내

안드로이드 앱의 파일(`src/app`)을 **글자 그대로** 웹에서 짓기 위한 모듈. 앱이 쓰는 JVM 이름을 같은 꾸러미 · 같은 이름으로 만든다. 앱 파일이 쓰는 만큼만 있다 — 새 이름이 필요하면 여기에 더한다(앱 파일은 고치지 않는다).

| 꾸러미 | 있는 것 |
| --- | --- |
| `java.io` | `File` · 입출력 흐름 · 읽개 · 예외. 파일은 메모리 디스크([`MemoryDisk`](src/web/kotlin/app/civilight/pro/core/jvm/MemoryDisk.kt)) 위에 있다 |
| `java.nio.file` | `Files`(옮기기 · 복사 · 지우기) · `StandardCopyOption` |
| `java.util.zip` | `ZipInputStream` · `ZipOutputStream` · `CRC32` |
| `java.security` | `MessageDigest`(SHA-256만) |
| `java.util` | `Collections.synchronized…`(받은 것을 그대로) |
| `java.lang` | `System` · `Math` |
| `app.civilight.pro.core.jvm` | `kotlin.io` · `kotlin.text` · `kotlin`의 JVM 전용 함수(`File.readText` · `String.format` · `synchronized` …)와 `Dispatchers.IO`. `kotlin.*` 꾸러미에는 새로 넣을 수 없어 여기 둔다 |

앞의 다섯 꾸러미는 앱 파일이 스스로 import한다. `java.lang`과 마지막 꾸러미는 JVM에서 저절로 보이던 것이라 `tools/sync-app.py`가 쓰는 파일의 `package` 줄 끝에 import를 덧댄다(줄 번호는 원본과 같다).

## 메모리 디스크
- `MemoryDisk("phone", files) { path, bytes -> … }` → `disk.root`를 앱의 `filesDir`처럼 넘긴다.
- 바뀐 파일은 **다 쓰고 닫을 때 · 이름을 바꾼 뒤**에 한 번 알린다. 점으로 시작하는 이름이 낀 경로는 알리지 않는다.
- 다 쓴 디스크는 `eject()`. 그 뒤로 그 자리의 쓰기는 `IOException`이 된다.

## 실제 JVM과 다른 점
- `File.usableSpace`는 어림값(있는 자리면 늘 1GB). 링크 · 다른 드라이브가 없고, 권한은 `setReadable`뿐이다.
- 디스크가 꽂힌 자리(`/phone-1`) 밖에는 만들 수 없다. 상대 경로는 `/`부터.
- `System.nanoTime()`은 부를 때마다 반드시 커진다(브라우저 시계가 거칠다).
- `System.identityHashCode`는 종류가 같은 물건끼리 값이 같다(웹에는 물건의 주소가 없다).
- `ZipOutputStream`은 항목의 크기 · CRC를 앞머리에 적는다. 줄이기(DEFLATE)는 zlib과 바이트가 다르다. ZIP64는 모른다.
- `String.format`은 `%d %x %X %o %s %c %b %f %n %%`만. 지역 설정이 없다.
- `synchronized` · `@Volatile`은 아무 일도 하지 않고, `Dispatchers.IO`는 `Default`와 같다(웹은 한 줄).

확인: `:core:check`(node로 도는 작은 실행). `core/check/MODULE.md`.
