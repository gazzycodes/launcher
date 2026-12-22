# Facet (working name)

A home screen for Android that restyles itself from three dials: minimal to geek, calm to loud, soft to sharp. No root needed.

- Every look sets the layout, colours, font, wallpaper, icons and clock together.
- Tap any piece to change only that piece. Everything can be undone.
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
| Notifications | Marks on icons, and what is playing |
| Calendar | Your next event |
| Physical activity | Steps today |
| Accessibility service | Only the "Lock the phone" gesture and opening the shade. It can't read your screen |

## For developers
- [Product spec](docs/SPEC.md)
- `core/` is the look engine in plain Kotlin, `app/` is the Android app, `mockup/` is the tappable web mockup.
- `./gradlew :core:test :app:assembleDebug`
- Fonts are under the SIL Open Font License, see `app/src/main/assets/fonts/OFL.txt`.
