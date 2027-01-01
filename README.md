<img src="docs/logo/icon.svg" width="96" alt="The logo: one half a plain disc, the other half a flower">

# Unplain

A home screen for Android that restyles itself from three dials: minimal to geek, calm to loud, soft to sharp. No root needed.

- Every look sets the layout, colours, font, wallpaper, icons and clock together.
- Tap any piece to change only that piece, or drag it anywhere. Everything can be undone.
- **Tidy grid**, if you like things in rows: from 4 by 6 to 10 by 10, or any size between. Drag things to the spot you want, or press Arrange.
- Places stay. Take an app off home and its spot waits with a box to add another one. A new app never moves the others.
- Size and font for every single piece: each app and its name, each widget, the clock. Drag an edge or a corner, as with tiles.
- **Large apps talk.** Pull an app wide or tall and it shows its latest message, the song that plays or your next events, with buttons to answer, pause or skip. Off until you say yes, for all apps or one by one.
- Move and resize right on home: the piece follows your finger and the others make room while you drag, in every look.
- **Two become one.** Hold an app over another and it offers what the pair can do: music and a clock make a sleep timer, a phone and a chat a direct line to one person, a camera and a chat take a photo that lands right in that chat, a calendar and a map take you to your next event. Let go quickly and it's a folder, as always.
- **Loose pieces.** Let everything on home fall, tilt the phone, throw things about, and tidy up with one press. At rest it uses no sensors and draws nothing.
- **Turn back the day.** Hold the clock and turn it with a finger: home shows that minute of today, with what waited then, also what you cleared since, and what you had open. Only on your phone, only today, off until you want it.
- **A familiar start** for anyone who is used to an ordinary home screen: rows, a dock, your own icons and wallpaper.
- Lock home, and nothing on it moves by accident. Looks and colours still change. Try to move something and it offers to unlock, for good or just this once.
- Seven clocks, with seconds and the date inside if you want them. The seconds stay on in every look and rest while home is out of sight.
- A short guide for new users. It can be skipped, and opened again from Settings.
- Pages follow your finger: swipe up for apps, left for widgets, and the other way to send them back. The buttons do the same.
- The list of all apps is laid out by the look too: words, stripes, stones, tiles, a honeycomb, a console.
- Widgets from any app, and a set that wears your look. Hold one to move or resize it, or to put it on home.
- Badges as numbers or dots, or none, with a page that lists every notification behind them. Once they are cleared and the app wasn't opened, a hollow ring stays for up to a day. Hold an icon to read what its marks mean. Time spent today shows as a small grey bar under an icon, and each mark has its own switch.
- Scenes switch the whole home by time, day, place, charging, headphones, Wi-Fi or the app you just left.
- Over every app: an edge panel with up to 24 apps and tools of your choice, your own notification shade, and a ring round the camera that follows your look, moves during calls and opens a live card where the player, each waiting app, the battery, the next event and the alarm open their own page. Each part of the ring can be changed.
- Edge lights: light along the edges of the screen for notifications, calls and charging, in your look's colours. If you ask for it, also on a dark, locked phone, without saying who wrote.
- Editing starts from any screen, and back returns to the same spot.
- Everything outside home can be styled too: the ring's card, the edge panel, the shade and all pages, with their own background, blur, colour, shape, size and outline. 17 finished sets change all of it in one press.
- Slide a thumb along the search bar to jump to a letter. A small row above it shows what you usually open at this hour.
- Hold an app to peek at what waits in it, and answer without opening it.
- **Explore** shows every feature as a small moving picture, and each place says once what it can do.
- Share the whole setup as a file or a code. It never holds your apps, places or habits.
- Shuffle for a surprise, or share a look as a short code or a QR picture. Read codes with the camera, from a picture, or by pasting them.
- It has no internet permission, so it can't send anything anywhere.

## Install
1. Open [Releases](../../releases) on your phone and tap the `.apk` file of the newest build.
2. Allow your browser to install apps if Android asks. In some countries Play Protect stops apps from outside a store when they can ask for accessibility or notifications. That is about where the app comes from. Turn Play Protect back on after installing.
3. Open it, keep the looks you like, then press **Make it my home screen**.

Needs Android 8 or newer. From build 14 on, new builds install over old ones and keep your setup.

## Coming from build 13 or older
Unplain now comes from URUJ Labs, and its name to Android changed from `com.uruj.launcher` to `com.urujlabs.unplain`. To Android that is a second app, so it doesn't install over the old one. Keep the old one until the new one has everything:
1. Install the new build and open it. It finds your old Unplain and shows these steps, too.
2. Press **Make it my home screen**.
3. Press **Open the old Unplain**. There, open your apps, press the gear, scroll down to **Your setup** and press **Save a backup**, then **Save**. Press Home.
4. Press **Pick the backup** and choose that file, the newest if there are several. The page says when it was saved.
5. Look at your home. If it's all there, say so, and allow what your setup uses.
6. Press **Remove it**, and Android uninstalls the old one.

What an old backup doesn't hold: widgets of other apps (their places and sizes are kept, tap the plus to choose them again), the picture behind your home if you chose one, and which readings you picked for the small widgets. Backups from build 14 on hold the picture and the readings, and know which widgets there were.

## Go back to your old home screen
Open **Apps**, then **Settings**, then **Switch home screen**, and pick your old one. Uninstalling also brings the old one back.

## What it asks for
Everything is optional and can be left off.

| Access | What it is for |
|---|---|
| Usage access | Most used apps, screen time, how big apps are, and which apps you opened, so their marks go |
| Notifications | Badges on icons, what is playing, what waits on the ring's card, and the edge lights. If you switch on its own shade, Peek, news on large apps or words on the ring's card, it also shows what your notifications say. That stays in memory while they wait and is never saved |
| Calendar | Your next event, or the next few on a large calendar app |
| Physical activity | Steps today |
| Display over other apps | The camera ring, the edge lights, the edge panel and your own shade on top of other apps |
| Accessibility service | Extras only: lock with a double tap, screenshots and split screen from the edge panel, and taps right on the ring. It asks for no screen content, so it can't read your screen. Google Pay and some other payment apps may refuse to pay while it is on, so leave it off if you pay by phone. One press turns it off |
| Rough location | Only for a scene that waits for a place, looked up only while home is on screen |
| Shizuku | Only for the power tools: freezing apps, clearing caches, colouring the phone, hiding status bar icons |

## For developers
- [Product spec](docs/SPEC.md), [privacy policy](docs/PRIVACY.md), [notes for the stores](docs/STORES.md)
- `core/` is the look engine in plain Kotlin, `app/` is the Android app, `mockup/` is the tappable web mockup.
- `./gradlew :core:test :app:assembleOpenDebug`

## Licence
Unplain is free software under the [GNU General Public License, version 3](LICENSE). Anyone may use, study, share and change it, and what they pass on has to stay open under the same licence.
The libraries and fonts inside keep their own licences, see [NOTICES.md](NOTICES.md) and `app/src/main/assets/fonts/OFL.txt`. All of them can be used together with this one.
