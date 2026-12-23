# Facet (working name)

A home screen for Android that restyles itself from three dials: minimal to geek, calm to loud, soft to sharp. No root needed.

- Every look sets the layout, colours, font, wallpaper, icons and clock together.
- Tap any piece to change only that piece, or drag it anywhere. Everything can be undone.
- Pages follow your finger: swipe up for apps, left for widgets, and the other way to send them back. The buttons do the same.
- The list of all apps is laid out by the look too: words, stripes, stones, tiles, a honeycomb, a console.
- Widgets from any app, and a set that wears your look. Hold one to move or resize it, or to put it on home.
- Badges as numbers or dots, or none.
- Scenes switch the whole home by time, day, place, charging, headphones, Wi-Fi or the app you just left.
- An edge panel and a battery ring round the camera work over every app.
- Shuffle for a surprise, or share a look as a short code or a QR picture.
- It has no internet permission, so it can't send anything anywhere.

## Install
1. Open [Releases](../../releases) on your phone and tap the `.apk` file of the newest build.
2. Allow your browser to install apps if Android asks.
3. Open it, keep the looks you like, then press **Make it my home screen**.

Needs Android 8 or newer. New builds install over old ones and keep your setup.

## Go back to your old home screen
Open **Apps**, then **Settings**, then **Switch home screen**, and pick your old one. Uninstalling also brings the old one back.

## What it asks for
Everything is optional and can be left off.

| Access | What it is for |
|---|---|
| Usage access | Most used apps, screen time, how big apps are |
| Notifications | Badges on icons, and what is playing. If you switch on its own shade, it also shows what your notifications say. That stays in memory while they wait and is never saved |
| Calendar | Your next event |
| Physical activity | Steps today |
| Accessibility service | The edge panel, the camera ring and the lock gesture. It asks for no screen content, so it can't read your screen |
| Location | Only for a scene that waits for a place, looked up only while home is on screen |
| Shizuku | Only for the power tools: freezing apps, clearing caches, colouring the phone, hiding status bar icons |

## For developers
- [Product spec](docs/SPEC.md)
- `core/` is the look engine in plain Kotlin, `app/` is the Android app, `mockup/` is the tappable web mockup.
- `./gradlew :core:test :app:assembleDebug`
- Fonts are under the SIL Open Font License, see `app/src/main/assets/fonts/OFL.txt`.
