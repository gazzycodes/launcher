#!/usr/bin/env bash
# Builds two older releases with the key this machine uses for tests, so an update from them can be tried for real.
set -eu
for n in 3 4; do
  git fetch -q --depth 1 origin "refs/tags/build-$n:refs/tags/build-$n"; git worktree add -q "../old$n" "build-$n"
  cp tools/e2e/old/OldSave.kt "../old$n/app/src/androidTest/kotlin/com/uruj/launcher/"
  cp tools/e2e/old/OldKeys.kt "../old$n/app/src/androidTest/kotlin/com/uruj/launcher/"; mkdir -p "../old$n/app/src/androidTest/java/com/uruj/launcher"; cp app/src/androidTest/AndroidManifest.xml "../old$n/app/src/androidTest/"; cp app/src/androidTest/java/com/uruj/launcher/Typer.java "../old$n/app/src/androidTest/java/com/uruj/launcher/"
  [ $n = 3 ] || sed -i 's#/\*MORE\*/#store.update { it.copy(prefs = it.prefs.copy(edgeItems = listOf(k[3], "tool:torch", k[4]), edgeLine = 80, ringKind = 3, ringColor = 0xff8800, shade = true)) }#' "../old$n/app/src/androidTest/kotlin/com/uruj/launcher/OldSave.kt"
  (cd "../old$n" && ./gradlew -q :app:assembleDebug :app:assembleDebugAndroidTest)
  mkdir -p "app/build/outputs/apk/old$n"; cp "../old$n"/app/build/outputs/apk/debug/app-debug.apk "../old$n"/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk "app/build/outputs/apk/old$n/"
done
