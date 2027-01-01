#!/usr/bin/env bash
# Builds two older releases, from before the app got its new id, with the key this machine uses for tests. MoveTest moves out of them. And fetches the real build 13, as people have it.
set -eu
for n in 10 13; do S="../old$n/app/src/androidTest/kotlin/com/uruj/launcher/OldSave.kt"
  git fetch -q --depth 1 origin "refs/tags/build-$n:refs/tags/build-$n"; git worktree add -q "../old$n" "build-$n"; cp tools/e2e/old/OldSave.kt "$S"; sed -i "s/\"news0\"/\"news$n\"/" "$S"
  o="../old$n/app/build/outputs/apk"; mkdir -p "app/build/outputs/apk/old$n"; (cd "../old$n" && ./gradlew -q :app:assembleOpenDebug :app:assembleOpenDebugAndroidTest)
  cp "$o/open/debug/app-open-debug.apk" "app/build/outputs/apk/old$n/app-debug.apk"; cp "$o/androidTest/open/debug/app-open-debug-androidTest.apk" "app/build/outputs/apk/old$n/app-debug-androidTest.apk"
done
curl -sSfL -o app/build/outputs/apk/old13/Unplain-13.apk https://github.com/gazzycodes/launcher/releases/download/build-13/Unplain-13.apk
