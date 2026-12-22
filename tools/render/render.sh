#!/bin/bash
# UI를 에뮬레이터 없이 PNG로 그린다(Robolectric). 프로젝트는 안 건드리고 임시 복사본에서 돈다.
#   tools/render/render.sh               전체
#   tools/render/render.sh tiles consent 일부만
set -euo pipefail
cd "$(dirname "$0")/../.."
SRC=$PWD
WORK="${TMPDIR:-/tmp}/dignify-render"
export OUT="$WORK/out" ONLY="$*"

rm -rf "$WORK/copy/app/src" "$OUT"
mkdir -p "$WORK/copy" "$OUT"
# git이 무시하는 파일(서명 키, Firebase 관리자 키)은 복사하지 않는다. local.properties는 SDK 경로라 필요하다.
{ git ls-files -co --exclude-standard; echo local.properties; } | while read -r f; do [ -f "$f" ] && echo "$f"; done \
  | rsync -a --files-from=- "$SRC/" "$WORK/copy/"

cd "$WORK/copy"
rm -f app/src/test/java/com/rta/dignify/*.kt
cp "$SRC/tools/render/RenderTest.kt" app/src/test/java/com/rta/dignify/
python3 - <<'PY'
import pathlib, re
for f in pathlib.Path('app/src/main/java').rglob('*.kt'):
    s = f.read_text()
    # 테스트가 private 화면을 부를 수 있게 하고, 실서버로 요청이 안 가게 한다.
    n = re.sub(r'(?m)^private ((?:enum |data |sealed |suspend )?(?:class|interface|object|fun) )', r'internal \1', s)
    n = re.sub(r'https://[a-z0-9.-]*run\.app', 'http://127.0.0.1:9', n)
    if n != s: f.write_text(n)
assert not any('run.app' in f.read_text() for f in pathlib.Path('app/src/main/java').rglob('*.kt')), '실서버 주소가 남았다'
g = pathlib.Path('app/build.gradle.kts')
g.write_text(g.read_text() + '''
android { testOptions { unitTests { isIncludeAndroidResources = true; all { it.maxHeapSize = "3g" } } } }
dependencies {
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
''')
PY
./gradlew -q :app:testDebugUnitTest --tests '*RenderTest*' --rerun
java "$SRC/tools/render/Sheet.java" "$OUT"
