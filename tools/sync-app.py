#!/usr/bin/env python3
"""안드로이드 앱의 화면 · 셈 파일을 웹 갈래로 옮긴다.

쓰는 법: python3 tools/sync-app.py <앱 저장소 폴더>

- 앱 모듈의 src/main/kotlin → 같은 모듈의 src/app/kotlin. 글자는 그대로이고, JVM에서 저절로 보이던 이름을 쓰는
  파일만 package 줄 끝에 import를 덧댄다(줄 번호는 원본과 같다).
- src/app 아래는 모두 이 스크립트의 것이다. 앱에서 없어진 파일은 여기서도 지운다. src/web은 건드리지 않는다.
- 이름이 …Android.kt로 끝나는 파일은 옮기지 않는다. 같은 이름의 함수를 웹이 src/web의 …Web.kt에 둔다. 빠진 것은 알려 준다.
- 웹에서 쓸 수 없는 것(android.* 등)이 남아 있으면 옮기기는 끝까지 하고, 자리를 모두 적은 뒤 1로 끝난다.
- 끝나면 어느 앱에서 왔는지 SYNCED에 적는다. 같은 앱에서 다시 돌리면 결과가 같다.
"""
import base64
import hashlib
import re
import subprocess
import sys
from pathlib import Path

WEB = Path(__file__).resolve().parent.parent
SHIM = "app.civilight.pro.core.jvm"
CHECK = "app.civilight.pro.core.check"
SHIM_DIR = WEB / "core/jvm/src/web/kotlin"

FEATURES = ["home", "scenario", "mindmap", "wiki", "settings"]
MODULES = [f"core/{m}" for m in ("model", "format", "plugin", "data", "designsystem", "brand", "ui", "navigation", "effects")] + [
    f"feature/{f}/{part}" for f in FEATURES for part in ("api", "impl")
]
# 시험까지 옮기는 모듈(:core:check가 node로 돌린다). 차례 = 물리는 차례.
TESTED = ["model", "format", "plugin", "data"]
# 시험의 몸에 이것이 있으면 저장소의 진짜 파일을 읽는 시험이다. 흉내에는 메모리 디스크뿐이라 뺀다.
REAL_DISK = "src/main/"
# :app에서는 껍데기 화면만. 나머지(액티비티 · 연결 서비스 · 알림)는 안드로이드에만 있다.
SHELL = ["Root", "Frame", "SideBar", "Nav", "Screens", "Peek"]


# 앱의 글자는 그대로 두고 웹의 짝이 불리게 하는 덧댐: 파일 → (그 파일이 쓰는 이름, 덧댈 import).
# Press의 `tap`이 부르는 combinedClickable은 웹에서 손가락 커서까지 단 것으로 바뀐다(core/designsystem/src/web의 HandCursor.kt).
# 앱의 `tap`이 스스로 pointerHoverIcon을 달면 지운다.
# RichClip의 CompositionLocalProvider는 웹에서 자판의 복사 · 붙이기까지 규칙에 잇는 것으로 바뀐다(core/ui/src/web의 WebClipboard.kt).
WEB_TWIN = {
    "core/designsystem/Press": ("combinedClickable", "app.civilight.pro.core.designsystem.combinedClickable"),
    "core/ui/RichClip": ("CompositionLocalProvider", "app.civilight.pro.core.ui.CompositionLocalProvider"),
}


def short(module, rel):
    return f"{module}/{Path(rel).stem}"


def skipped(module, rel):
    """옮기지 않는 파일인지. rel = src/main/kotlin 아래 경로."""
    if rel.endswith("Android.kt"):
        return True
    return False


# ── 코드 읽기 ─────────────────────────────────────────────
def code_only(src):
    """주석과 글자열 속을 빈칸으로 바꾼다(길이 · 줄은 그대로). 글자열 속 ${…}의 코드는 남긴다."""
    out = list(src)
    n = len(src)
    i = 0
    stack = []  # 글자열 종류('"' 또는 '"""')와 ${ 안의 중괄호 깊이

    def blank(a, b):
        for k in range(a, min(b, n)):
            if out[k] != "\n":
                out[k] = " "

    mode = None  # None = 코드, '"' · '"""' = 글자열 안
    depth = 0
    while i < n:
        if mode is None:
            if src.startswith("//", i):
                j = src.find("\n", i)
                j = n if j < 0 else j
                blank(i, j)
                i = j
            elif src.startswith("/*", i):
                level, j = 1, i + 2
                while j < n and level:
                    if src.startswith("/*", j):
                        level, j = level + 1, j + 2
                    elif src.startswith("*/", j):
                        level, j = level - 1, j + 2
                    else:
                        j += 1
                blank(i, j)
                i = j
            elif src[i] == '"':
                q = '"""' if src.startswith('"""', i) else '"'
                stack.append((mode, depth))
                mode, i = q, i + len(q)
            elif src[i] == "'":
                j = i + 1
                while j < n and src[j] != "'" and src[j] != "\n":
                    j += 2 if src[j] == "\\" else 1
                blank(i + 1, j)
                i = j + 1
            else:
                if src[i] == "{":
                    depth += 1
                elif src[i] == "}":
                    if depth == 0 and stack:  # ${ … } 끝
                        mode, depth = stack.pop()
                        i += 1
                        continue
                    depth -= 1
                i += 1
        else:
            if src.startswith("${", i):
                stack.append((mode, depth))
                mode, depth, i = None, 0, i + 2
            elif mode == '"' and src[i] == "\\":
                blank(i, i + 2)
                i += 2
            elif src.startswith(mode, i):
                if mode == '"""':
                    while src.startswith('"', i + 3):  # 닫기 앞의 따옴표
                        i += 1
                i += len(mode)
                mode, depth = stack.pop()
            else:
                blank(i, i + 1)
                i += 1
    return "".join(out)


DECL = re.compile(
    r"^(?:@[\w.]+(?:\([^)\n]*\))?[ \t]+)*"
    r"((?:(?:public|private|internal|inline|open|abstract|const|enum|annotation|data|sealed|suspend|operator|infix|value|fun(?=[ \t]+interface)|tailrec|lateinit|override)[ \t]+)*)"
    r"(fun|val|var|class|object|interface|typealias)[ \t]+(?:<[^\n(]*?>[ \t]+)?(?:[\w.<>?*, ]+\.)?`?(\w+)`?",
    re.M,
)


def package_of(code):
    m = re.search(r"^package\s+([\w.]+)", code, re.M)
    return m.group(1) if m else ""


def declared(path, private=False):
    """맨 바깥에 선언한 이름들: (꾸러미, 종류, 이름, 줄). 비공개는 뺀다."""
    code = code_only(path.read_text(encoding="utf-8"))
    pkg = package_of(code)
    return [
        (pkg, m.group(2), m.group(3), code.count("\n", 0, m.start()) + 1)
        for m in DECL.finditer(code)
        if private or "private" not in m.group(1).split()
    ]


# ── 웹에서 쓸 수 있는 이름 ─────────────────────────────────
class Rules:
    # Compose Multiplatform에도 있는 꾸러미. 여기 없는 androidx는 쓸 수 없다.
    GOOD = (
        "androidx.compose.", "androidx.navigation3.", "androidx.lifecycle.", "androidx.savedstate.",
        "androidx.collection.", "androidx.window.core.layout.", "androidx.navigationevent.",
    )
    # 그 가운데 안드로이드에만 있는 것.
    BAD = re.compile(
        r"androidx\.compose\.("
        r"ui\.res\.|ui\.viewinterop\.|ui\.tooling\.|ui\.window\.DialogWindowProvider|"
        r"ui\.platform\.(LocalContext|LocalView|LocalConfiguration|LocalResources|ComposeView|AbstractComposeView|AndroidUriHandler|ViewCompositionStrategy)\b|"
        r"ui\.graphics\.(asAndroid\w+|asImageBitmap|asComposePath|asComposeRenderEffect)\b|"
        r"foundation\.layout\.(imeAnimationTarget|imeAnimationSource|isImeVisible)\b|"
        r"material3\.dynamic\w+)"
    )

    def __init__(self):
        self.java = set()
        self.calls, self.members, self.types, self.lang = set(), set(), set(), set()
        for f in sorted(SHIM_DIR.rglob("*.kt")):
            internal = {n for n in re.findall(r"^internal .*?\b(?:fun|val|class|object)\s+(\w+)", f.read_text(encoding="utf-8"), re.M)}
            for pkg, kind, name, _ in declared(f):
                if name in internal:
                    continue
                if pkg == SHIM:
                    (self.calls if kind == "fun" else self.members if kind in ("val", "var") else self.types).add(name)
                else:
                    self.java.add(f"{pkg}.{name}")
                    if pkg == "java.lang":
                        self.lang.add(name)

    def allowed(self, path):
        if path.startswith(("java.", "javax.")):
            pkg = path[:-2] if path.endswith(".*") else None
            return any(path == j or path.startswith(j + ".") or (pkg and j.startswith(pkg + ".")) for j in self.java)
        if path.startswith("androidx."):
            return path.startswith(self.GOOD) and not self.BAD.match(path)
        return not path.startswith(("android.", "dalvik.", "com.google.android."))

    def imports(self, code):
        """package 줄에 덧댈 import."""
        body = re.sub(r"^import .*$", "", code, flags=re.M)
        words = set(re.findall(r"\b\w+\b", body))
        shim = (
            any(w in words and re.search(rf"\b{w}\s*(?:<[^()\n]*>)?\s*[({{]", body) for w in self.calls)
            or any(w in words and re.search(rf"\.{w}\b|\b{w}\b", body) for w in self.members if w != "extension" or ".extension" in body)
            or bool(words & self.types)
        )
        add = []
        if any(re.search(rf"(?<![\w.]){w}\.", body) for w in self.lang):
            add.append("java.lang.*")
        if shim:
            add.append(f"{SHIM}.*")
        return add


NAME = re.compile(r"(?<![\w.])(?:androidx?|javax?|dalvik|com\.google\.android)(?:\.\w+)+(?:\.\*)?")
OTHER = re.compile(r"(?<![\w.])R\.(?:drawable|font|string|color|raw|dimen|mipmap|id|style)\.\w+|::class\.java\b|\.javaClass\b")


def leftovers(code, rules, own):
    """웹에서 쓸 수 없는 것: (줄, 이름). [own] = 그 모듈의 src/web이 같은 이름으로 만들어 둔 것."""
    out = []
    for m in NAME.finditer(code):
        if not rules.allowed(m.group(0)) and m.group(0) not in own:
            out.append((code.count("\n", 0, m.start()) + 1, m.group(0)))
    for m in OTHER.finditer(code):
        if not (m.group(0).startswith("R.") and package_of(code) + ".R" in own):
            out.append((code.count("\n", 0, m.start()) + 1, m.group(0)))
    return sorted(set(out))


# ── 자원 ─────────────────────────────────────────────────
def literal(text):
    swap = {"\\": "\\\\", '"': '\\"', "$": "\\$", "\n": "\\n", "\r": "\\r", "\t": "\\t"}
    return '"' + "".join(swap.get(c, c) for c in text) + '"'


def bundled(app):
    """앱에 넣은 테마 · 템플릿(assets)을 코드로 싣는다."""
    base = app / "core/data/src/main/assets"
    files = sorted(p for p in base.rglob("*") if p.is_file() and not p.name.startswith("."))
    rows = "".join(f"        {literal(p.relative_to(base).as_posix())} to {literal(p.read_text(encoding='utf-8'))},\n" for p in files)
    return (
        "package app.civilight.pro.core.data\n\n"
        "/** 앱에 넣은 테마 · 템플릿(안드로이드 assets와 같은 파일). tools/sync-app.py가 만든다. */\n"
        f"object Bundled {{\n    val files: Map<String, String> = mapOf(\n{rows}    )\n\n"
        "    /** [dir] 폴더에서 이름이 [suffix]로 끝나는 것의 글, 이름 차례로. */\n"
        "    fun texts(dir: String, suffix: String): List<String> =\n"
        '        files.entries.filter { it.key.startsWith("$dir/") && it.key.endsWith(suffix) }.sortedBy { it.key }.map { it.value }\n}\n'
    ).encode()


def resources(app):
    out = {"core/data/src/app/kotlin/app/civilight/pro/core/data/Bundled.kt": bundled(app)}
    for f in sorted((app / "core/designsystem/src/main/res/font").glob("pretendard_*.otf")):
        out[f"web/src/app/resources/fonts/{f.name}"] = f.read_bytes()
    for f in sorted((app / "core/brand/src/main/res/drawable").glob("ic_*_fg.xml")):
        out[f"core/brand/src/app/composeResources/drawable/{f.name}"] = f.read_bytes()
    for m in MODULES:
        for f in sorted((app / m / "src/main/assets/licenses").glob("*")):
            out[f"web/src/app/resources/licenses/{f.name}"] = f.read_bytes()
    return out


# ── 옮기기 ───────────────────────────────────────────────
def sources(app):
    """(앱 파일, 모듈, 웹 자리, 앱 안 경로)."""
    for m in MODULES:
        base = app / m / "src/main/kotlin"
        for f in sorted(base.rglob("*.kt")):
            yield f, m, f"{m}/src/app/kotlin/{f.relative_to(base).as_posix()}", f.relative_to(base).as_posix()
    base = app / "app/src/main/kotlin/app/civilight/pro"
    for f in sorted(base.glob("*.kt")):
        if f.stem in SHELL or f.stem.endswith("Android"):
            yield f, "shell", f"shell/src/app/kotlin/app/civilight/pro/{f.name}", f.name


def tests(app, dirty):
    """앱의 시험 → core/check/src/app. 웹에서 못 쓰는 것이 남은 모듈([dirty])의 시험은 뺀다(그 모듈이 아직 지어지지 않음)."""
    out, cases, held = {}, [], []
    for name in TESTED:
        base = app / f"core/{name}/src/test/kotlin"
        if held or f"core/{name}" in dirty:
            held.append(f"core/{name}")
            continue
        for f in sorted(base.rglob("*.kt")):
            # 휴대폰에만 있는 파일(…Android.kt)의 시험은 그 파일처럼 옮기지 않는다.
            if any((app / f"core/{name}/src/main/kotlin").rglob(f"{f.stem.removesuffix('Test')}Android.kt")):
                continue
            text = f.read_bytes().decode("utf-8")
            code = code_only(text)
            pkg = package_of(code)
            text = re.sub(r"^import (?:kotlin\.test|org\.junit)\.", f"import {CHECK}.", text, flags=re.M)
            text = text.replace("import kotlinx.coroutines.runBlocking", f"import {CHECK}.runBlocking")
            text = re.sub(r"javaClass\.getResource\((.+?)\)!!\.toURI\(\)", r"resource(\1)", text)
            head = re.search(r"^package[ \t]+[\w.]+", text, re.M).end()
            text = text[:head] + f"; import java.lang.*; import {SHIM}.*; import {CHECK}.*" + text[head:]
            out[f"core/check/src/app/{name}/{f.relative_to(base).as_posix()}"] = text.encode()
            at, found = 0, list(re.finditer(r"^(?:internal )?class (\w+)|@Test\s+(?:suspend )?fun\s+(`[^`]+`|\w+)", text, re.M))
            for m, after in zip(found, found[1:] + [None]):
                if m.group(1):
                    at = m.group(1)
                elif REAL_DISK not in text[m.end():after.start() if after else None]:
                    cases.append(f"    Case({literal(at + '.' + m.group(2).strip('`'))}) {{ {pkg}.{at}().{m.group(2)}() }},\n")
    # 시험이 읽는 자료(src/test/resources): node에는 파일을 함께 싣지 않으므로 글로 넣는다.
    files = []
    for name in TESTED:
        base = app / f"core/{name}/src/test/resources"
        if f"core/{name}" not in held:
            files += [f"    {literal(f.relative_to(base).as_posix())} to {literal(base64.b64encode(f.read_bytes()).decode())},\n" for f in sorted(base.rglob("*")) if f.is_file() and not f.name.startswith(".")]
    out["core/check/src/app/index/AppResources.kt"] = (
        f"package {CHECK}\n\n/** 앱의 시험이 읽는 자료(Base64). tools/sync-app.py가 만든다. */\ninternal val AppResources: Map<String, String> = mapOf(\n{''.join(files)})\n"
    ).encode()
    out["core/check/src/app/index/AppCases.kt"] = (
        f"package {CHECK}\n\n/** 앱에서 옮겨 온 시험. tools/sync-app.py가 만든다. */\ninternal val AppCases: List<Case> = listOf(\n{''.join(cases)})\n"
    ).encode()
    return out, held


def main():
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    app = Path(sys.argv[1]).resolve()
    if not (app / "core/model/src/main/kotlin").is_dir():
        sys.exit(f"앱 저장소가 아님: {app}")

    rules = Rules()
    out = resources(app)
    seen = {}

    def own(module):
        if module not in seen:
            seen[module] = {f"{p}.{n}" for f in (WEB / module / "src/web/kotlin").rglob("*.kt") for p, _, n, _ in declared(f)}
        return seen[module]

    bad, android = [], []
    touched = 0
    for f, module, to, rel in sources(app):
        if skipped(module, rel):
            if rel.endswith("Android.kt") and (module != "core/effects" or "/effects/light/" in rel):
                android.append((f, module))
            continue
        text = f.read_bytes().decode("utf-8")
        code = code_only(text)
        left = leftovers(code, rules, own(module))
        for line, what in left:
            bad.append((module, f.relative_to(app).as_posix(), line, what))
        add = rules.imports(code)
        word, twin = WEB_TWIN.get(short(module, rel), ("", ""))
        if twin and re.search(rf"\b{word}\(", code) and "pointerHoverIcon" not in code:
            add.append(twin)
        if add:
            m = re.search(r"^package[ \t]+[\w.]+", code, re.M)
            if not m:
                sys.exit(f"package 줄이 없음: {rel}")
            text = text[: m.end()] + "".join(f"; import {a}" for a in add) + text[m.end():]
            touched += 1
        out[to] = text.encode("utf-8")

    checks, held = tests(app, {b[0] for b in bad})
    out.update(checks)

    changed = removed = 0
    for path, data in out.items():
        p = WEB / path
        if not p.is_file() or p.read_bytes() != data:
            p.parent.mkdir(parents=True, exist_ok=True)
            p.write_bytes(data)
            changed += 1
    for m in MODULES + ["shell", "web", "core/check"]:
        base = WEB / m / "src/app"
        for p in sorted(base.rglob("*"), reverse=True):  # 깊은 것부터
            if p.is_dir():
                if not any(p.iterdir()):
                    p.rmdir()
            elif p.relative_to(WEB).as_posix() not in out:
                p.unlink()
                removed += 1

    def git(*a):
        r = subprocess.run(["git", "--no-optional-locks", "-C", str(app), *a], capture_output=True, text=True)
        return r.stdout.strip() if r.returncode == 0 else ""

    dirty = len([x for x in git("status", "--porcelain", "--untracked-files=all", "--", "core", "feature", "app").splitlines() if x])
    digest = hashlib.sha256()
    for path in sorted(out):
        digest.update(path.encode() + b"\0" + hashlib.sha256(out[path]).digest())
    (WEB / "SYNCED").write_text(
        f"앱 커밋 {git('rev-parse', 'HEAD') or '알 수 없음'}" + (f" + 커밋하지 않은 파일 {dirty}개" if dirty else "") + "\n"
        f"옮긴 파일 {len(out)}개 · sha256 {digest.hexdigest()}\n",
        encoding="utf-8",
    )
    print(f"옮긴 파일 {len(out)}개(바뀜 {changed} · 지움 {removed} · import 덧댐 {touched})")

    if held:
        print(f"시험을 옮기지 않은 모듈: {', '.join(held)}(웹에서 못 쓰는 것이 남아 아직 지어지지 않음)")

    # …Android.kt의 이름 가운데 웹에 없는 것.
    missing = []
    for f, module in android:
        for pkg, kind, name, line in declared(f):
            if f"{pkg}.{name}" not in own(module):
                missing.append(f"  {f.relative_to(app).as_posix()}:{line}  {kind} {name}")
    if missing:
        print(f"\n웹에 없는 …Android.kt의 이름 {len(missing)}개(옮긴 파일이 쓰면 {'…Web.kt'}에 만들어야 함):")
        print("\n".join(missing))

    if bad:
        print(f"\n웹에서 쓸 수 없는 것이 남은 파일 {len({b[1] for b in bad})}개 · {len(bad)}곳(…Android.kt로 떼어 내야 함):")
        last = None
        for module, path, line, what in bad:
            if module != last:
                print(f"\n[{module}]")
                last = module
            print(f"  {path}:{line}  {what}")
        sys.exit(1)


if __name__ == "__main__":
    main()
