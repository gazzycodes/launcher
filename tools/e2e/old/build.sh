#!/usr/bin/env bash
# Builds three older releases with the key this machine uses for tests, so an update from them can be tried for real.
set -eu
for n in 3 10 11; do
  git fetch -q --depth 1 origin "refs/tags/build-$n:refs/tags/build-$n"; git worktree add -q "../old$n" "build-$n"
  cp tools/e2e/old/OldSave.kt "../old$n/app/src/androidTest/kotlin/com/uruj/launcher/"
  [ $n = 3 ] || sed -i 's#/\*MORE\*/#store.update { it.copy(prefs = it.prefs.copy(edgeItems = listOf(k[3], "tool:torch", k[4]), edgeLine = 80, ringKind = 3, ringColor = 0xff8800, shade = true)) }#' "../old$n/app/src/androidTest/kotlin/com/uruj/launcher/OldSave.kt"
  # the tidy grid, sizes and the guide came with build 8. Whoever uses build 8 has seen or skipped the guide
  [ $n = 3 ] || sed -i 's#/\*GRID\*/#store.change { it.copy(look = it.look.pin("layout", 11).pin("seconds", 1).pin("cols", 6).pin("rows", 8)) }; store.change { it.size(k[3], 2, 1) }; store.change { it.size(k[2], 1, 2) }; store.change { it.trim("clock") { t -> t.copy(font = 6) } }; store.change { it.leave(k[5]) }; store.update { it.copy(prefs = it.prefs.copy(met = it.prefs.met + "guide")) }#' "../old$n/app/src/androidTest/kotlin/com/uruj/launcher/OldSave.kt"
  # build 9 brought the dock and apps that show their news. This one also has home locked, so the lock has to be there afterwards
  [ $n = 3 ] || sed -i 's#/\*NINE\*/#store.change { it.copy(look = it.look.pin("dock", 1).pin("date", 1)) }; store.update { it.copy(prefs = it.prefs.copy(grow = true, lockHome = true, met = it.prefs.met + "news'$n'")) }#' "../old$n/app/src/androidTest/kotlin/com/uruj/launcher/OldSave.kt"
  o="../old$n/app/build/outputs/apk"; mkdir -p "app/build/outputs/apk/old$n"
  # since build 8 there are two versions, the open one and the one for Google Play
  if [ $n != 3 ]; then (cd "../old$n" && ./gradlew -q :app:assembleOpenDebug :app:assembleOpenDebugAndroidTest); cp "$o/open/debug/app-open-debug.apk" "app/build/outputs/apk/old$n/app-debug.apk"; cp "$o/androidTest/open/debug/app-open-debug-androidTest.apk" "app/build/outputs/apk/old$n/app-debug-androidTest.apk"
  else (cd "../old$n" && ./gradlew -q :app:assembleDebug :app:assembleDebugAndroidTest); cp "$o/debug/app-debug.apk" "$o/androidTest/debug/app-debug-androidTest.apk" "app/build/outputs/apk/old$n/"; fi
done
