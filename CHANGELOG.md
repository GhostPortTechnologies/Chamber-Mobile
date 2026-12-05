# Changelog

## Unreleased: native Android app (T-0358), push (T-0349)

- Native push, ported from the PR #2 Java code to Kotlin: same rules (content-free wake-up, Allow/Deny only for short
  readable commands and only after unlocking, nothing on the lock screen). A tap opens the Questions tab.
  Signing out drops the push token and clears Chamber's notifications. Push stays off until the Firebase config lists
  the `.dev` test app. Built and unit tested in CI, not yet tried on a phone.
- One shared sign-in vault and API client for screens, push and notification buttons.
- The Questions screen and the confirm prompt mark hidden characters in an agent's request, like notifications do.
- CI: the signing-key and fingerprint steps are shared actions (`.github/actions/`), not copies in each job.
- Driving mode (T-0321), on by default. While Android's activity detection says you're in a vehicle, or you tapped
  "I'm driving now", the app shows one hold screen with nothing to read or tap, holds its notifications, removes
  Allow/Deny buttons, and refuses answers from notifications. When the drive ends, one quiet notification says what
  waited. "I'm not driving" (fingerprint or PIN) pauses it for this trip: until the vehicle has stopped 10 minutes
  and a new trip starts, or 12 hours. Turning it off completely is in Settings only, behind a plain warning, a tick
  and fingerprint or PIN, and is refused while the phone says you're in a vehicle. Settings is new (sign out moved
  there). Not yet: telling agents you're driving (needs the server), a spoken alert, Android Auto.
- Weak signal: a message that fails to send stays in the box to try again (it used to be cleared at once and lost).
  A line says when Chamber can't be reached, and after reconnecting the app reloads what changed meanwhile, which
  the live stream never announced. A 502 while Chamber restarts now backs off instead of reconnecting every second.
- Alerts without Google (T-0388): on a phone without Google Play (GrapheneOS, for example), alerts come through a
  UnifiedPush app such as ntfy from F-Droid. The wake-up is encrypted to this phone's keys and says only "wake"; the
  app then asks Chamber what is waiting, with the same rules as Google's push (driving mode, Allow/Deny only after
  unlocking, sign-out stops it). A message that didn't decrypt, or says anything else, wakes nothing. Settings >
  Notifications shows the route, offers the choice on a phone with both, says which push servers the workspace
  allows when Chamber refuses one, and has "Send a test notification". UnifiedPush connector 3.3.6. Built and unit
  tested in CI, not yet tried on a phone.
- Sign-in fixes from the first phone test (28 Nov): a wrong password or code now says so (it used to clear the screen
  without a word); an expired code goes back to the password step; the code box shows unless Chamber says the account
  has no authenticator code (as on the web page). Opening Chamber when loading the account fails now says why, with
  "Try again" and "Sign out", instead of a spinner forever. Test builds add what failed to the message.
- Rooms: a direct-message room is read the way Chamber sends it, a list of its two people. The app expected yes/no
  and could not open for anyone with a direct-message room (found by the first phone test, 28 Nov). The other replies
  the app reads (messages, tickets, questions, changes) were checked against live data and the live source.
- Crash on first sign-in fixed: asking for the notifications permission closed the app ("Can only use lower 16 bits
  for requestCode"), because the fingerprint library pulled in an old fragment library. It is now pinned to 1.8.9.
- Crash report: if the app stops because of a bug, what failed is kept on the phone and shown the next time it
  opens, with "Copy details". Nothing is sent by the app.
- Look (second phone test, 28 Nov): the app is always in Chamber's dark colours, as the website opens by default.
  With the phone in light mode it had used Android's default purple for every colour it didn't set. Every colour is
  now set, and the status and gesture bars keep light icons. The tabs have icons, and Questions shows a count. Rooms
  and direct messages are listed under their own headings, and a direct message is named for the other person
  ("Ben", not "Ana & Ben"). Tickets and questions are cards, and priority is coloured as on the web. Lock, Settings
  and Back are icons. Headings and labels use a monospace font, like the web. "Signed in as" is only in Settings now.
  The icons are from Google's Material Icons (Apache License 2.0), credited with the licence text in NOTICES.md.
- The app names itself (T-0428): every request says "Chamber-Android/" and the app's version, so Chamber's
  "new sign-in" email no longer shows "okhttp/4.12.0". Nothing about the phone or the person is in it.
- Looks like the website (T-0434, third phone test, 29 Nov: "looks like its own app"): the app now copies Chamber's
  website at phone width instead of looking like a standard Android app. All text is in the monospace font at the
  website's sizes. The website's header (☰, CHAMBER, the room, Lock, Settings) and its tabs sit across the top, in place
  of the bottom bar. Rooms open from ☰ in a panel from the left, and the Chat tab opens straight into the last room.
  Chat is in flat rows with the website's avatars and colours, grouping, day dividers and "mentions you" mark.
  Tickets sit in the website's panels and cards, and buttons, input boxes and dialogs are the website's.
  The tab icons are gone, so NOTICES.md now lists three icons.
- Chat like the website, part two (T-0444, fourth phone test, 30 Nov): the Questions tab is gone, and agents'
  questions show above the message box in every room, as on the website, with the whole request, the time left,
  Allow once (fingerprint or PIN) and Deny. A room opens on its newest message with no scrolling through its history.
  New messages follow only if you were already at the newest, otherwise a "New messages ↓" pill shows, and each room
  keeps its place. Messages are formatted as on the website: bold, italic, code and code blocks (diffs in colour),
  lists, quotes, tables, links that open only when tapped and always show their address, ticket numbers that open
  the ticket, and @mentions. Long messages are cut with "more". The gear opens the website's menu (Settings,
  I'm driving now, Help, Lock now, Sign out), and Lock stays one tap away in the header.
- Build checks (T-0436): each unit test class and its result is posted on the build as a notice anyone can read,
  and the build fails if a test class didn't run, ran no tests or skipped one, or if any test failed (T-0491).
- Open-source licences (T-0425): Settings has an About panel with the app's version and "Open-source licences", which
  lists every library the app is built with, and the open-source code inside Google's Play services and Firebase
  libraries, each with its full licence text, and a filter. The build makes the list from the resolved dependencies
  (the AboutLibraries Gradle plugin, at build time only and offline) and from the notice files inside Google's
  libraries, so it can't go out of date. The build fails if a library brings a licence the app has no text for.
- Privacy (T-0528): Chamber's card in recent apps is blank, so nobody glancing at the phone can read a chat there. On
  Android 13 and later screenshots of Chamber still work; on Android 8 to 12 the only way is FLAG_SECURE, which also
  blocks screenshots there. Lock is in every header now (Settings, a ticket, turn off driving, the licences), and every
  button, tab and row is at least 48dp tall. CI runs an emulator test on Android 8, 12L and 14. The gear menu no longer
  breaks a label mid-word ("Setti / ngs", phone test 5 Dec): the label keeps its width and the note wraps, as on the web.
- Lock holds (T-0527): Lock now is kept on the phone before anything is sent, so with no signal, or after Android closes
  the app, Chamber still opens only to the unlock screen. Android keeps sending the lock to Chamber until it gets
  through, and an unlock Chamber accepted cancels it, so it can never lock Chamber again later. Locking clears Chamber's
  notifications and buzzes, and while it is locked a push shows nothing of what is waiting. The unlock screen says why
  it locked: you, after a while without use, because Chamber was closed, or Chamber. Typing counts as using Chamber, on
  any keyboard (volume and media keys don't), so the idle lock no longer fires mid-message.
  After an unlock or a sign-in the app reports again that it is open: before, Chamber's "closed" rule could lock it
  again a few minutes after an unlock.
- Allow from a notification needs a fingerprint that names the command (T-0526): "Allow once" on a question's
  notification opens a Chamber screen with the agent and the whole command (hidden characters shown), and Allow there
  asks for a fingerprint or the PIN, naming the agent and the command. The question is read again from Chamber before
  it is shown and before the answer. "Not now" leaves it waiting. Deny stays one tap on the notification; if Chamber
  wants the password again first, the notification says "Open Chamber to deny" and nothing is answered.
- Roles (T-0530): the app reads everything Chamber says about who you are: your workspace role, whether you may
  approve, the server console and routers entries, billing, budget and preferences, and from /account/me the account
  and its workspace (also for a requester, whom the app's main call refuses). Approve and Reject follow Chamber's own
  answer from the workspace's approval rules; when it is no, both are off with one line saying why (a viewer not named,
  a requester, an agent, a locked workspace). Anything Chamber hasn't said counts as no.
- Driving mode tells Chamber (T-0529): starting and stopping a drive ("I'm driving now", the phone noticing a vehicle,
  "I'm not driving", a trip ending) and turning the mode off or on are sent to Chamber, so it holds alerts on every
  device and agents see that you're driving. The phone's own hold never waits for that. A change that can't be sent
  yet is kept and sent by Android when there is a network; while Chamber is locked it waits for the unlock (Chamber
  refuses it until then; a server change to accept a start while locked is T-0531). Settings says what is sent and
  who sees it, and so does a one-time notice the first time driving detection is on.
- Lock and driving one tap away (T-0533): Quick Settings tiles "Lock Chamber" (locks at once, also from the phone's
  lock screen with Chamber closed; while locked it only opens the unlock screen) and "Chamber driving" (a tap starts
  driving; while driving it opens the "I'm not driving" check; a long-press opens Settings). Long-press Chamber's icon
  for "Lock now" and "I'm driving now". Nothing from another app can lock, unlock, start driving or answer: Chamber's
  one public entry takes only a word that opens a page, and a test checks the manifest opens nothing else.
- CI: when an emulator test fails, the failed test, any app crash and Gradle's error show as annotations anyone can
  read, as the unit tests' results do (T-0528 follow-up; job logs need a signed-in account).
- Tickets as a queue (T-0318): "Needs your decision" comes first, ordered so an agent waiting to start is first,
  then priority, then whatever has waited longest; each card shows how long it has waited and the first line of what
  it asks. "Your to-dos" (approved steps for a person) and "Agents' work" are kept apart. Approving still happens
  only inside an opened ticket, one at a time (no batch approve: team rule). The tab fetches only open tickets
  (about 60 of ~400 today; the full list is over 1 MB) and fetches done and rejected ones only when asked.

## Unreleased: PR #2, Android push (compiled and unit tested only, not tried on a real phone)

- Native Firebase push that carries no content. The phone asks Chamber what is waiting, as `sw.js` does.
- Allow once and Deny on a notification, only for commands that are fully readable there (300 characters, 4 lines,
  no hidden characters), only after unlocking (Android 12+), and only if the question is still the same one.
- Nothing about the question shows on a locked screen. A tap opens the question.
- Answers Chamber's "Send a test notification" check.
- The sign-in is kept out of cloud backup and phone-to-phone transfer.
- Waiting on: the Firebase config secret, and Chamber's server accepting and sending to native tokens (T-0335).
- iOS push waits for the Apple Developer account (T-0323).
- Test builds are private draft releases.

## 0.1.0 (unreleased): PR #1, Capacitor shell

- Capacitor 8 app for Android and iOS that loads the hosted Chamber app
  (`https://chamber.ghostporttechnologies.com/app`), so sign-in and every Chamber release work as in the browser.
- Navigation limited to Chamber's domain (`allowNavigation`, `WKAppBoundDomains`). Other links open in the
  system browser.
- "Chamber is offline" page (`www/offline.html`) via `server.errorPath`.
- Chamber icon on a dark `#0A0D0B` adaptive-icon background, plus splash screens.
- GitHub Actions: Android debug APK artifact on every PR, unsigned iOS simulator build; Gradle errors show as
  annotations.
- First green build 2026-11-21: run 44963784892 (Android ✅, iOS ✅).
- Android: the app keeps Chamber clear of the status bar, camera cutout, gesture bar and keyboard (native padding,
  dark bars with light icons). The header's buttons were under the clock and battery icons. iOS and the web app get the
  proper fix in Chamber itself (T-0338). **Verified** by the owner on their Android phone, 2026-11-22 (build a34020b).
- Docs: README (why native, against ROADMAP.md) and `docs/SOP.md`.
