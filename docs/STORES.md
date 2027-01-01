# Notes for the stores
Draft from 24 December 2026, written from what the code does. Nothing has been submitted anywhere.

## Two versions from one source
| | `open` | `play` |
|---|---|---|
| For | F-Droid, GitHub | Google Play |
| Everything unlocked | Always | Until selling is switched on, then with one purchase, once |
| Payment library | None | Google Play Billing |
| Can go online | No | No. The right that the payment library adds is taken out again |

- `core/.../Pro.kt` is the only place that decides what is Pro. `Shop.kt` exists once per version and is the only place that talks to a store.
- Selling is off in both. In `app/src/play/.../Shop.kt`, `ON` switches it on, after a one-time product named `pro` exists in the Play Console and a licence tester has bought it there. The price is set in the Console.
- Pro stands in front of the editors for the ring, the lights and the pieces, scenes, and all but the first four finished sets. It never takes away what is already set up, and someone else's setup always loads whole. Scenes that came with such a setup can always be opened, changed, switched off and removed. Locked sets carry a small "Pro", and while something is sold, settings has a page that says what it adds.
- The payment library isn't free software. The owner of the code may still offer that version, because the GPL binds everyone else, not the owner. Someone else's contribution would need their agreement to that first.
- Both versions have the same app id, so one replaces the other only when both are signed with the same key.

## Google Play
### Where it stands
| Rule | State |
|---|---|
| Target Android 16 (API 36), required for new apps since 31 August 2026 | Done in build 7 |
| Edge to edge and the new back gesture | Done in build 7 |
| Permission to see all apps (`QUERY_ALL_PACKAGES`) | Not used any more. A `<queries>` list covers it |
| Precise location | Not used any more. Rough only, while home is on screen |
| A page before accessibility, with a clear yes and no | In the app |
| Privacy policy, in the app and at a public address | In the app under Settings, Privacy, and in `docs/PRIVACY.md`. It has to name the developer the way the Play listing does |
| Android App Bundle | `./gradlew :app:bundlePlayRelease`. Play signs what people get, with its own key or the one uploaded to it |
| 16 KB memory pages | Checked on each build that is tested |

### Permissions someone will ask about
| Permission | Needed for | In the Console |
|---|---|---|
| Accessibility service | Lock, screenshot, split screen, recent apps, touches on the ring. No screen content, no events | Accessibility declaration, with a video. Not marked as an accessibility tool, because it isn't one |
| Notification access | Badges, edge lights, own shade, Peek, news on large apps, the ring card | Describe it in the listing |
| Usage access | Screen time, most used, app sizes, the hour row | Describe it in the listing |
| Display over other apps | Ring, edge lights, edge panel, shade | Describe it in the listing |
| Rough location | Scenes that wait for a place | Data safety: not collected, it stays on the phone |
| Calendar | Next event | Data safety: not collected |
| Physical activity | Steps of today | The health apps form may ask about it |
| Change system settings | The brightness slider in the shade | None known |

### Data safety form
- Does the app collect or share any of the required user data types? **No.** Google counts data as collected when it leaves the phone. The app has no internet permission.
- A setup that someone sends is sent by them, through an app they pick.
- Android's own backup may hold `home.json`. That is Android's service, not ours.

### The accessibility video
Record it on a phone with the release build, without cuts:
1. Open Unplain, then Apps, Settings, Accessibility extras.
2. Press **Turn it on**. Stay on the page that explains it long enough to read it, and scroll to its end.
3. Press **Not now**, and show that nothing changed.
4. Press **Turn it on** again, then **Agree**, and turn it on in Android's list.
5. Go home, tap an empty spot twice, and show the phone locking.
6. Open the edge panel and take a screenshot from it.

Text for the form: "Unplain is a home screen. It uses the AccessibilityService API only to perform global actions that a person asks for (lock screen, screenshot, recent apps, split screen, power menu, quick settings) and to receive touches on the ring it draws around the front camera. It does not retrieve window content, receives no accessibility events, and collects or shares no data."

### What could still get it rejected
- **Accessibility.** A person at Google decides whether a home screen may use it for this. If they say no, everything but the extras works without it, so a version without the service is possible.
- **The power tools.** They use Shizuku to run commands that Android keeps from ordinary apps. Other apps on Play do this too, but Google's rule on changing the phone's settings leaves room to object.
- **One undocumented call** opens Android's own shade or quick settings when the extras are off. It is common in home screens. Google warns about such calls and could stop them.
- **Notification and usage access** get a closer look in new apps from new developers.
- **The name.** Nothing called Unplain was found in a web search. That is not a trademark check.

Not a rejection, but it takes time: a new personal developer account first needs a closed test with at least 12 testers who stay in it for 14 days without a break. After that Google asks how the test went, and usually answers within seven days ([Google's page](https://support.google.com/googleplay/android-developer/answer/14151465)).

## F-Droid
- The licence is the GNU GPL, version 3 (`LICENSE`).
- The listing's words and icon are in `fastlane/metadata/android/en-US`, where F-Droid looks for them. The pictures go into `images/phoneScreenshots` there.
- Builds from source with `./gradlew :app:assembleOpenRelease`, with no secret: without the key it signs with a test key.
- Libraries: AndroidX and Compose, Kotlin, kotlinx (all Apache 2.0), ZXing core (Apache 2.0), Shizuku API (MIT). The fonts are under the SIL Open Font License. No trackers, no ads, no Google Play services.
- One of the download addresses in `settings.gradle.kts` is Google's copy of Maven Central. F-Droid may want only the original.
- F-Droid advises an app id from a domain the developer owns. `com.urujlabs.unplain` stands for urujlabs.com. If URUJ Labs doesn't own that domain, ask F-Droid before submitting. The id changed once already, with build 14, and everyone had to move by hand. It should stay from here on.
- The version number comes from the build server. F-Droid needs it written in `app/build.gradle.kts` for each release.
- F-Droid signs with its own key, unless its build comes out identical to ours. Someone who changes between the two has to install again, so save a backup first.
