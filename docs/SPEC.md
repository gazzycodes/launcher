# Product spec

Name: Unplain (until build 6 it was called Facet). Made by URUJ Labs. App id: `com.urujlabs.unplain` (until build 13: `com.uruj.launcher`).

## What it is
A home screen that looks like nobody else's after about a minute, with nothing to design by hand.
It is made for one person's daily use first. It goes from almost empty to full instrument panel, and moving between them is one drag.

## Rules that hold everywhere
1. Works without root. Everything except the power tools also works without Shizuku.
2. Works offline by design. The app has no internet permission, so nothing it reads can leave the phone.
3. Never shows made-up data. Without a permission, that spot says "Allow" or shows something else.
4. A change is one step to undo.
5. Nothing moves or redraws while the phone is idle or the home screen is hidden.
6. Settings never sit below a list that grows. Things you can tap look tappable.
7. It can't leave you without a home screen: after two stops in a row, a plain list of apps takes over.
8. Going back to the old home screen is one button in Settings.

## The look engine
A look is three dials, a seed and a few pinned choices.

| Dial | From | To |
|---|---|---|
| d | Minimal | Geek |
| e | Calm | Loud |
| s | Soft | Sharp |

The dials and the seed decide layout, colours, font, wallpaper, icon style, clock and shapes together, so they always fit each other.
Text colours are checked for contrast on every look. A pinned choice stays put while the dials move.
The same look is always the same code (`core/`), checked against the mockup's version (`mockup/`) on 400 looks.

**Layouts:** Whisper, Horizon, Poster, Strata, Rail, Orbit, Pebbles, Bento, Hive, Cockpit, Terminal.

**Share code:** the whole look in about ten characters, or a picture with a QR code. It holds no apps and nothing personal.

## Stages

### Stage 1: a launcher for every day
- First run: keep or pass on finished looks, shown on your own apps. What you keep sets the start.
- Dials, shuffle, undo and redo, saved looks, share codes and QR.
- Tap any piece to change only that piece, down to one icon, or drag it anywhere on the screen.
- All apps with search, hidden apps, icon packs, folders, drag to rearrange, hold menu with app shortcuts.
- Command bar: sums, timers, settings pages, "what grew", "unused", "most used", "more geek".
- Widgets from other apps on their own page or at the top or bottom of home, fitted on four columns and resized by dragging. Our own widgets are drawn in the look. Built-in readings for battery, next event, steps, screen time and storage.
- Home, all apps and widgets are one surface: a page follows the finger, settles by speed, and is pushed back the same way. Each swipe can do something else instead, and buttons do the same as swipes.
- The list of all apps has one layout per home layout. Search sits at the thumb, with the best answer right above it.
- Badges: numbers, dots or off. They are the only coloured mark on an icon, and they show on home, in folders and in every list. The number is how many of an app's notifications wait in the shade, not how many messages are unread. That includes silent ones, ones that can't be swiped away, and a group of which only the heading was sent. What only says that something runs (a service, a download, a player, a route) doesn't count, nor what Android itself hides: paused apps, Do not disturb, and a chat that is or was in a bubble and was swiped away, which Android keeps without showing it. A page lists every notification by when it came and what kind it is, never what it says, tells what counts and why not, and clears one nobody can find in the shade. If Android keeps it even then, it isn't counted until its app changes it. Any app can be left out. Holding an icon says what each of its marks means. Android tells a home screen nothing about unread messages whose notification is gone.
- Facts about an app itself are grey: a bar under the icon for how much it was used today next to the one used most, a small moon for an app left alone for two weeks, and, only if switched on, an arrow for one that grew by more than 50 MB in the last days. Each has its own switch.
- An icon with no clean symbol shows its real picture in the look's two colours.
- Gestures, backup and restore, simple home after repeated stops.

### Stage 2: scenes and living icons
- Scenes: a different look, and different apps if you want, by time, day, charging, headphones, Wi-Fi or the app you just left. Later by place.
- The hollow ring: something came since the app was last opened and is out of sight now. It stands where the number stood, in the same colour, and never beside a number. It shows after a swipe, "Clear all", a notification whose time ran out, a restart, a chat that Android keeps hidden, and when notification access was away for a while. It doesn't show when the app took its notification back, since then it was dealt with, nor after a tap on it. It gets weaker by the hour and is gone after a day, or once the app is opened. A folder shows the strongest ring among its apps.
- Holding an icon says how many came since the app was last opened and when the newest did. An update counts when the app wrote it later than before and doesn't ask Android to stay quiet about it.
- What is still in the shade after its app was opened doesn't count any more, until something new comes with it. Opening from home, a shortcut or a tapped notification is always known. From recent apps or another app, only Android knows, and tells it with usage access; the page about icons says so. Not known at all: messages unread inside an app, one read on another device after it was cleared here, and apps opened in a work profile from elsewhere.
- Icons that show what an app does: used today, growing, silent for months, waiting notifications.
- Shared readings from Tracker Map and Storage X-ray, if they are installed.

### Stage 3: power tools (need Shizuku)
- Freeze and unfreeze apps, clear all caches, limit background use.
- System colours matched to the look, status bar icons, hidden settings.
- Each tool says what it will do first and has a way back.

### Stage 4: beyond the home screen
- Edge touch layer over any app, live bar around the camera, replacement notification shade.

## What Android keeps closed
- The system font on most brands.
- The real lock screen.
- The insides of other apps.
- Freezing apps or clearing every cache at once without Shizuku.
- Clearing the cache of one app from outside. Even with Shizuku, Android 14 and 15 ignore it, so the launcher opens Android's own page.

### State of the stages
Stages 1, 2 and 3 are written, except the shared readings from Tracker Map and Storage X-ray. Stage 4 is written.

### Over other apps
- The usual way is Android's plain permission to display over other apps. The status bar lies above such a window and takes every touch there, so a small unseen spot right under the camera stands in for the ring: tap for the card, pull for the shade, hold for the editor. It can be switched off.
- The ring's card holds the player, up to four apps that have something waiting, and up to three readings: battery, next event, next alarm, storage, or the call that is on. Each is a plate of its own and opens its own thing: the player, that very notification, the battery page, the event, the alarm. It names apps and numbers; what notifications say only shows when someone switches that on. Over a locked screen it names neither apps nor events.
- The edge panel is pulled out and stays until something in it is tapped, or a tap beside it or a push back closes it. Sliding to an app and letting go is a choice on its page.
- With the accessibility extras on, the service draws instead: the ring itself takes the finger, the shade can be pulled from the top left corner of the status bar, and a double tap there locks the phone. The top right corner still opens Android's shade.
- Turning the extras off hands everything back to the plain way at once. Some payment apps refuse to pay while any accessibility service from an unknown app is on, so nothing but the extras depends on it.
- Locking without the extras works with Shizuku, the same as the power button. A device admin could lock too, but Android then asks for the PIN instead of a finger the next time, so that way isn't used.
- Calls are noticed by the phone's sound mode, without any call permission. An app that calls without that mode isn't noticed.
- The card listens to the player only while it is open.

### Edge lights
- Four thin windows along the edges, there only while they shine. Touches go through them. Nothing listens or draws in between.
- They show a new notification (one that Android itself would sound or show, and only its app's colour), a ringing phone, and the charger going in.
- Locked with the screen on: Android draws the lock screen above such windows, so they only show there with the accessibility extras.
- Locked and dark: the panel is off, so an app has to wake the screen to show anything. Android's always-on display is closed to apps. If someone asks for it, and the phone is locked with a PIN, pattern or password, a black page with only the lights wakes the screen once per notification, at most every 15 seconds, never in a pocket, face down or with battery saver. It then takes the lock screen's own short time to go dark, or goes dark at once with Shizuku or the extras. It never says who or what. Android's own lock screen is seen for a moment before and after, and Android can drop its own pop-up over the page, both by the person's own lock screen rules.
- The camera ring stays away from the lock screen for the same reason. The extras could draw it there, but it would lie over the lock screen's own signs.
- They are part of a shared setup, except for waking a dark phone, which everyone decides for their own.

### Asking first
- Before Android asks for anything, a page of our own says what is read, what for and what is kept, with "Agree" and "Not now". Leaving it is a no. Accessibility has a page to itself.
- Which apps are installed is asked with a list of what a home screen looks for (apps that open, widgets, icon packs), not with the permission to see everything.

### Editing
- Editing starts from home, the app list, the widgets page, the shade, settings or a scene. That place stays on screen above the tray and changes with it. Done, back and pushing the tray down all return there, scrolled to where it was.
- Nothing in the editor closes when another piece is tapped; it moves to that piece.

### Pieces, sets and setups
- A piece (ring card, edge panel, shade, pages) keeps only what someone changed. The rest follows the look. Text stays readable on any background, by the same rules as home.
- Blur works from Android 12, where the phone allows it. Elsewhere the slider isn't shown, and the page says why.
- A finished set is a look, one style for all pieces and a ring. It never switches anything on.
- A whole setup is a code that starts with `UNPLAIN1.` (older ones start with `FACET1.` and still load): compressed JSON with the look, scenes, saved looks, ring, edge panel, shade, gestures and pieces. Apps, folders, hidden apps, places, Wi-Fi names and permissions are left out when it's made, and again when it's read. Short ones also show as a QR picture that camera apps open here. The app reads looks and setups from a picture or from a photo taken with the phone's own camera app, so it needs no camera permission.

### Tidy grid and places
Layout 12 is a grid that is only ever picked by hand: the dials and Shuffle don't land on it, and nobody's home changes to it by itself. Sizes are 4x6, 5x5, 5x7, 6x6, 6x8, 8x8 and 10x10, or any number of columns from 3 to 10 and rows from 3 to 12. Each size remembers its own arrangement. Apps, folders, the clock, the look's widgets, widgets from other apps: everything takes whole cells, can be dragged to a free one and resized by its edge. Arrange fills the grid from the top without holes.
What leaves home leaves its place behind, in every layout: a box to add another app, an empty spot, or closed up as before, as chosen in Layout. A new app takes the first free place and moves nothing. When home is full, it asks who makes room.

### Sizes and fonts of single pieces
Every piece can have its own width and height, font and text size: each app (and the names of all apps together), each widget of the look, the clock, the date, and widgets that wear the look. Widgets drawn by other apps can be resized, but their fonts are up to those apps. All of it is part of a shared setup, apart from what belongs to single apps. Codes from older builds still load and leave these things as they are.

### Move and resize
"Move and resize" shows home at its full size, with every piece ready to be taken. The picked piece has a frame and grips on its edge and corner. It follows the finger exactly while a soft shape shows where it will land, and the others slide aside at once, on the grid and in every free look. Nothing is kept before the finger lifts, and one drag is one undo. In a free look a piece grows only as far as the others can still step aside. A free icon that is pulled one way becomes a tile, and an icon again near its old size.
An app that is dragged on home can be dropped at the top to take it off.

### News on large apps
An app with a tile of about 112 by 78 dp or more shows a small panel, and a flat one from 128 by 42 dp shows a line. What it shows, in this order: the song its player plays, with cover and buttons; what its notifications say, a conversation from its end, several of them one line each; for a calendar the next events. With nothing new it is a plain large icon. A tap on the words opens what the notification opens, buttons do what they say, and an answer is typed in a sheet. It is off until someone says yes, which is asked the first time an app gets large enough, and can be switched for all apps or for one. The words stay in memory only.

### A familiar home
The first question of all: something new, or what someone is used to. The second is the tidy grid of 5 by 7 with names, the lowest row as a dock without names, the apps' own icons and the phone's own wallpaper, with a soft shade behind the clock and the dock so they can be read on any picture (its strength is under Wallpaper). On a first start the two buttons at the bottom are off then, and holding an empty spot opens Move and resize, with widgets and style right there. Explore, the guide and Layout offer the same later, as one step of undo.

### Two apps made into one
An app held over another for a moment shows what the two can become, before the finger lifts. A quick drop is a folder, as always, and dropping on a folder adds to it. Moving the finger a little to the side picks another offer. The pairs:
- Something that plays and a clock: a sleep timer of 15 to 90 minutes. The minutes left count on home. A tap starts or stops it. It needs notification access, asked for when it is first used.
- A phone or a contacts app and a chat: a direct line to one person, from the people that the chat app offers to home screens.
- A camera and a chat: the camera app takes a photo, and it lands in that chat, ready to send. It needs no access to photos.
- A calendar and a map: the way to the place of the next event.
Two apps side by side is not among them: Android opened only one after the other when a home screen asked for that, on 12, 14, 15 and 16, on a large screen too.
"Take apart" puts both back. All of it is one undo.

### Loose pieces
Off at first. A press in Explore, a gesture of choice, or a shake if that is switched on, lets go of everything on home: it falls, bumps, rolls and settles, tilts with the phone and can be thrown. Every piece still opens with a tap. Tidy up brings everything back, and Undo lets it lie again. The setup never changes. Nothing is drawn once it rests, the sensors listen for 15 seconds after the last movement at most, and leaving home stops both.

### Turning back the day
Off until switched on. Then holding the clock turns home back: a finger round the clock or along a line of the day goes to any minute of today. Badges, the news on large apps, the list of what waited and what was open are those of that minute. "Now", back and the home button return. It only knows what came after it was switched on. What it keeps, and what it never keeps, is in the privacy policy.

### Clock
All seven clocks can show seconds and the date. Only the clock is redrawn each second, and only while home is what you see: not behind another app or page, not with the screen off. Seconds belong to the person and not to one look, so they stay on whichever way another look comes: a card, a dial, a shuffle, a code, a finished set or a scene.

## The lock on home

Lock home is one switch, shown wherever things can be moved: beside the grid sizes, on the Style and Edit pages, in the bar for moving and resizing, in the menu of a held app, in Settings and in the guide.

- While it is on, nothing on home moves, grows, shrinks, comes or goes, whichever way it is tried: a drag, a grip, a slider, the menu, a + box, a widget, another layout or grid size, the dock, a folder. A shake does nothing either.
- Every such try is answered with one bar: Unlock, or Just this once. Both go on with what was wanted. "Once" ends when home is back.
- Dials, colours, fonts, shuffle, other looks, finished sets, scenes and loaded setups still work. They come without their own arrangement.
- Undo still works, and an app that is uninstalled still leaves its place.

### Guide
Six cards that try things out for real, shown once after the first setup, never to someone who had the app before. Skip and back work on every card, and Settings opens it again.

### Hints and Explore
- Each place says one thing the first time someone is there. Leaving counts as having seen it. Explore can bring them all back.
- In Explore only the two pictures nearest the middle move, three times each.

### This hour
- The row counts what Android still remembers of the last 12 days, near this time of day, with recent and similar days counting more. Nothing is stored.

### What a data link needs
Tracker Map and Storage X-ray would each offer a small read-only provider that only apps signed with the same key can open:
- Tracker Map: for each package, how many trackers it reached today and how many times.
- Storage X-ray: for each package, its size and how much it grew in the last 7 days.
Android only lets same-key apps talk like this when all of them are signed with one key, or when each app checks the other's certificate. The second way fits here, because the apps have their own keys.

### Moving in
- A new app id makes a new app. Android lets neither read the other, so the old one's own backup file carries the setup. The new one leads through it, step by step, and each step can be left and taken up again.
- The old one can only be removed once its setup is here, someone has looked at home and said so, and this one is the home screen. Android asks once more.
- While the old one is installed and not stopped, the ring, lights, panel and shade of the new one rest, so nobody sees two of each.
- Widgets of other apps belong to the app that added them. Their places and sizes stay as spots with a plus.
- Permissions have to be given anew. The page lists only those that the setup uses.
- The code that knows the old id is `Old.kt`.

## How it is checked
- `core`: rules and share codes, on every build.
- Emulator run (`.github/workflows/emulator.yml`): the app is used like a person would, with a picture of every screen, then the real build is stopped on purpose, hammered with random taps and measured while idle.
- An ordinary day, on Android 9, 12, 14, 15 and 16: leaving home and coming back in every usual way, while typing, in full screen, on its side, in a split screen, after a call, a lock or a restart. Home has to be clean each time: no keyboard, no page, card or panel left over.
- Badges are checked with real notifications of every kind against what Android itself holds: in every look and list, while apps are paused or stopped, the screen is off, and after Android let go of the connection.
- Updates are tried from older builds that were set up and used. Nothing may be lost.
- The move from build 13, which has another app id, is walked through with the real build 13 from the release page: set up richly, backup, new app, home, old one removed, restart. Also broken off in the middle, and done twice.
- Only a real phone can show: battery over a day, how the brand's own gesture bar behaves, real icon packs, and feel.
