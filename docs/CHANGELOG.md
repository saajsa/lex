# Legum Lex Client App — Changelog

**The rule (owner, 2026-12-25):** every change to this app is recorded here, under **Unreleased**, in the same commit as the change.
Before every release, when the version is bumped, Unreleased becomes that version with its date, and `docs/release-notes/<version>.md`
is written. No release without both. Kept from 0.9.4 onwards; 0.2.2 to 0.9.2 were never recorded here (see the git log).
The version in `app/build.gradle.kts` and the name of the release on Google Play must be the same.

Groups: Added, Changed, Fixed, Removed. One line a change, in plain words, with its REQ number where it has one.

## Unreleased

- A CV opens in the same viewer as the orders, with zoom, pages, night reading, Share, Download and Print; applicants can read their own under Profile And CV (REQ-184).
- A new application to the team reads as a resume: the person and enrolment, About, Experience, Education and At A Glance, with one Accept button at the foot (REQ-184).
- About You and Profile And CV keep education apart from experience, with one sentence for each job and a list of skills (REQ-184).
- A junior or clerk with one office is taken straight to it when the app starts; with several, to the one last open; Back from its Home leaves the app (REQ-184).
- A junior's or clerk's case page is drawn as the counsel's: the black case card and the hearings with their orders, view only; less space above the search on their Cases page (REQ-184).
- For juniors and clerks the "Office Of" head is on Home only; every other page starts with its own title, with a back arrow where it was opened from another page (REQ-184).
- A junior's or clerk's Home is simpler: no bar above it, "Welcome Back" with the office, role and today's date, then the four cards; the ring, the week's curve and Next Hearings are gone (REQ-184).
- "Who is signing in?" after Google says "email address"; in debug builds the sample associates are first in the Debug list (REQ-184).

### Changed
- Every choice of a workspace, or of opening one, is one page: cards to swipe, one button each, Close at the top right (REQ-184).
- A counsel's own side is "Personal Workspace"; an office they assist in is "Office Of" and the senior's name, also at the top of that office's screens (REQ-184).
- The profile row "Seniors You Assist" is now "Your Workspaces" (REQ-184).
- A junior's or clerk's Home looks like the counsel's Home: their own details, a ring for the next 30 days, the week's hearings, tiles and next hearings (REQ-184).
- A paused Counsel Workspace shows its card greyed with the reason, with the offices and Sign Out; it no longer leads to the Client Area (REQ-184).
- The app no longer closes by itself right after a sign-in (REQ-184).
- Small things: no light strip under a junior's bar; the Diary tile leaves out kinds with none; one person with two workspaces is not asked "Who is signing in?"; the removal of a workspace is said; headings break evenly (REQ-184).
- The choice of a workspace carries the Legum Lex mark, and its small words ("Office Of", "Personal Workspace") are darker and heavier (REQ-184).
- Removing, or losing, the Counsel Workspace while on the counsel side shows "No workspace yet." (or the offices you assist in), never the Client Area (REQ-184).
- A junior or clerk can open their own workspace with the same Google address; Switch Account is refused by the server for an account of the other side (REQ-184).

### Removed
- No way from the Counsel side to the Client Area, and none back, by a button: sign out and use the other door. "Where To Today?" is gone; somebody holding both, from before the side was kept, opens their Personal Workspace (REQ-184).

## 0.9.8 (22): 2027-01-01

Carries everything in 0.9.7, which was not uploaded.

- The side you sign in on, Client or Counsel, is the side that opens, and it is kept until you sign out; "Where To Today?" is no longer asked at every opening (REQ-183).
- The workspace switch left the header; Profile has one row, "Open Client Area" or "Open Counsel Workspace", for somebody who holds both (REQ-183).
- The top of the screen names the side: "Client Area", and "Counsel Workspace" on counsel pages off Home; messages say "Client Area" too, not "Client Portal" (REQ-183).
- A client who signs in on Counsel without a workspace is offered to open one, join a counsel or go to the Client Area; a notification names its side (REQ-183).
- Juniors and clerks: their screens look like the rest of the team screens (yellow main button, labelled fields, hearing cards, Last Day as a field).
- For juniors and clerks (REQ-177): one sign-in for everybody (Google or mobile, on either side), and applying from a join link (pasted, scanned or opened) with photo, Bar Council card and CV.
- Your Workspaces, and the counsel's diary view only for a junior or clerk: home, calendar, cases, one case, cause list and alerts, with tabs by the permissions the counsel gives (REQ-177).
- My Profile for a junior or clerk: photo, CV, short profile, mobile by code, resigning in three steps, record of service and asking the office to delete the account (REQ-177).
- Signing out no longer says "Your session has ended" when a request was still running.
- Team in the app, version 0.9.8: the connection to the server for counsel and associates, and juniors and clerks signing in with everybody else (REQ-177).
- One sign-in door: where a person lands follows from who they are; somebody who is both a client and a junior or clerk is asked; an unknown account on the Counsel side is offered its own workspace or joining a counsel, and the Counsel sign up has "Joining a counsel? Open their link" (REQ-177).
- Joining needs the mobile confirmed by its code; there is no Later (REQ-177).
- A counsel who assists sees the list as "Seniors You Assist" (REQ-177).
- Team for counsel: a Team button in the counsel navigation with the count waiting; people, join link with QR code, applications with profile and CV, accepting, permissions and resignations; Hide From Juniors And Clerks on a case (REQ-177).
- While the team is on, Team takes the place of Upgrade in the counsel navigation (REQ-177).
- Counsel can change their own photo on Profile, as seen on the join link (REQ-177).
- A counsel who assists a senior opens those workspaces from their profile (Seniors You Assist); Upgrade is on the profile while the team is on.
- A junior or clerk sees no word of credits on the calendar; a very large file is refused instead of closing the app; an opened CV is removed when its page closes (REQ-177).

## 0.9.7 (21): 2026-12-29

Prepared as 0.9.6 on 28 December, which was never uploaded; everything below goes out in 0.9.7.

- Orders are shown only with their hearings (and under Orders On The File), no longer in a case's Docket. In Documents they are in a group of their own (REQ-159).
- A New Order alert (the phone's notification or the Alerts list) opens the case at that order, marked, with its price; nothing is charged before a press. A tapped alert also waits for the sign-in or for its own account, and reads itself, so the bell goes down (REQ-178).
- An order the platform already holds asks "Open This Order?" with the button "Open" (REQ-178).
- Fetch Again From Court is not offered on a kept order that has nothing to charge for, as on the website (REQ-178).

### Changed
- In the Cases list one tap opens the case; the card no longer unfolds and the Open Case button is gone (REQ-164).
- A counsel's hearing cards are drawn like the diary's: a coloured edge, the date with its year, the list or what the case is next for, orders as plain icons, and the judge named only where the judge changes (REQ-164).
- On the case card, Watch is a signal icon beside Details and Update From Court, and connected High Court cases open from a blue box over the next case (REQ-164).
- The counsel workspace no longer names where its data comes from: "The court shows", "Accept The Court's Date", "Search Court Records" (REQ-165).
- Purposes, the High Court list, stage and category that arrive in capitals are read as words; judicial and statute short forms stay in capitals (REQ-164, REQ-163).
- Case and party names are shown in proper case however they were typed or sent, for counsel and clients (REQ-163).
- A counsel's case page shows one list of hearings as small cards, High Court and district alike: item number or purpose, Heard, Listed or Not Listed, and the orders as icons. A fetch that costs credits says how many first. Court check notes, the separate listings and orders cards and the Date History are gone from the page (REQ-163).
- Sign In and Sign Up on the landing page are the size of the Client and Counsel buttons, and the monogram in the corner folds again on each change between them while the word beside it rolls over (REQ-158).
- Opening a client account is now inside the entry window, as on the web: who is registering, the documents read as they upload, details, address, mobile with its code, and sending it to the firm. Onboard Now, Fix And Resubmit, the desk's offers and Sign Up all lead there (REQ-158).
- The last screen of a sign up reads from the top, to the left; the step buttons sit as far from the foot as in the design (REQ-158).
- Register As Counsel is now inside the entry window, as on the web: the steps, a Bar Council list card to confirm, and Verify Now or Later (REQ-158).
- Signing in: the typed password and code are kept in memory only, and TalkBack names each field once (REQ-158).
- Landscape: the sign-in and sign-up screens no longer cut the field or the header (REQ-158).
- Counsel sign up follows the mockup's measures; a certificate is added from a card with a sheet for the camera, a photo or a file (REQ-158).
- A signed-in enquirer is no longer signed out when the app starts, by the report button asking for their reports too early (REQ-152).
- One entry window after the splash, as on the web: the mark glides into the corner, a landing page for Client or Counsel, Sign In with its logos, and Sign Up. It opens on the side used last (REQ-158).

### Removed
- The separate Become A Client form and opening an account by chat with Lex (REQ-158).
- The separate Register As Counsel screens (REQ-158).
- Choose Your Side, the side screens, the old sign-in card, the Lex button on Sign In with its menu, hint and chat, and the date and maxim (REQ-158).

- Splash: the mark is back to its earlier size, the fold is slower and the finished mark stays a moment longer (REQ-156).
- Splash: the app icon no longer flashes on the system launch screen before the animation on some phones (REQ-156).
- Splash: an advocate's bands fold into the monogram, replacing the still mark; a tap skips it (REQ-156).

### Fixed
- Google sign-in: the built-in fallback client ID is now the current web client; the old one was deleted.

### Added
- A bug button on signed-in screens opens Report A Problem, fades when idle and is in the tour; sending a report is animated (REQ-152).
- A date the court has withdrawn stays on its day, marked as the server words it, and is counted apart from listed cases (REQ-149).

- Report A Problem and My Reports, in More and in Your Profile, and Report This on failed screens; shown once the server takes reports (REQ-151).

### Changed
- Projects: a folder card with the status in its tab, the team and progress beside it; tapping it opens the project, in place of expanding and swiping (REQ-155).
- Add By Case Number (High Court): the price line before the find says the credits are used even if you don't add the case (REQ-144).

### Fixed
- Add By Case Number asks District Courts or High Court every time: a lost connection or a server failure shows Try Again instead of opening District Courts (REQ-144).

## 0.9.5 (20): 2026-12-27

### Added
- High Court cases: Add By Case Number asks District Courts or High Court on two cards, the same wizard follows, and the case page shows the court's details, listings, orders, connected cases and advocates, with the Court Check state and price. Shown only when the server offers the High Court, which is switched off (REQ-144).
- "Included" or the credits on paid actions, "Not confirmed yet" with Update From Court at No Charge, and Turn On Checks after a plan has ended, each only when the server says so (REQ-144).
- Plan: while a plan runs no second one is sold (to change, cancel first), a failed payment is said as such with Manage In Google Play, and a Google account that holds another counsel's plan is told so before any payment (REQ-145).
- Plan: continue a cancelled plan that still runs, without paying again for days already paid, only when the server offers it (REQ-145).

### Changed
- Plan: once the server sends the new plans (switched off now), the plans, prices, "Included" lines, names, order and trial come from it; a trial shows only when Google Play has it, a plan whose Google Play price differs is not offered, and a plan off sale stays listed for the counsel who holds it (REQ-145).
- Add By Case Number: the court step shows the case type once (REQ-145).
- Counsel Workspace shows the short cause title, "X & Ors. vs. Y & Anr."; the case page's details keep every name (REQ-126, 225df8d).
- A case with a CNR but no hearings or no next date says that it isn't updated yet (REQ-137).
- Finding a case: shorter messages when the court is slow, gives no answer or its site is down, and after Stop Waiting. A failure of our own server
  is no longer called the court's (REQ-137).
- Case page: with a date shown, the card below no longer says No Hearings Yet. It says Earlier Hearings Not Loaded, or No Earlier Hearings once
  the court's record was read (REQ-137).
- Cause List without a connection: a shorter message (REQ-137).
- Counsel Home: the profile card starts closed, and stays as the counsel leaves it. Its last line is one District, never a court room (REQ-140).

### Removed
- Counsel Home: editing Chambers and Where You Practise on the profile card. They are changed on the website's profile page (REQ-140).

### Fixed
- Case page: long party names are set smaller on up to three lines, and the second party is always shown (REQ-144).
- Calendar and Cause List: a second quick swipe of the week no longer stops the swipe (REQ-137).
- Finding a case: "Nothing Charged" shows only when the request never left the phone. When the connection breaks on the way, a new message,
  Your Connection Dropped, asks to try again soon and says that nobody is charged twice (REQ-137; needs the server's fix against double
  charges, REQ-137 part B, first; so do No Answer Yet and You Stopped Waiting).
- Case page: when the diary could not be read, the next-case button says Try Again instead of looking like the last case (REQ-137).
- Counsel Home: no marks for the years at the Bar when the years are not known (REQ-137).
- Paying by Razorpay: when the payment page ends without an answer, the app no longer says that nothing was paid. It asks to check the invoice
  before paying again (REQ-137).

## 0.9.4 (19): 2026-12-21, the first public release

Named 0.9.4 on Google Play; the bundle in it was built as 0.9.3, so the app itself says 0.9.3. Written on 2026-12-25 from the commits after
0.9.1 (17) and the notes in `docs/kb/app/features.md`. So it covers 0.9.2 (18) too, a closed test of 2026-12-19 that has no commit of its own.

### Added
- Plans for counsel: a Plan screen with Google Play subscriptions for up to 25 or 50 cases, and a 14-day free trial with the 25-case plan for a
  verified counsel who has added a case (REQ-118).
- Verified mark for counsel, and Verify Your Account with certificate and PAN. A rejected certificate keeps the workspace open (REQ-116).
- See Plans where credits run short, and a Plan card on the Credits screen (REQ-118).
- Enrolment number in three parts, and Is This You? from the Bar Council roll (REQ-117).
- Your State in Profile, asked before a paid plan (REQ-121).
- Delete Account in Profile: a request that can be cancelled (REQ-123).
- Next Case on the case page, in the diary's own order.
- While the court's site is slow: a note, Stop Waiting, and a screen of its own when no answer comes.

### Changed
- Register As Counsel: the certificate and PAN are optional at sign-up, and the workspace opens once the mobile is confirmed (REQ-116).
- Counsel Home in two panels, with the profile details behind an arrow (REQ-119); one mark for each year at the Bar (30 at most) and a badge
  with the years.
- The case page: a dark case card with a Watch switch, quick actions as symbols in place of the three-dot menu, Needs Your Eye with the two
  dates side by side, and hearings in three columns. The eCourts mark is a symbol alone: one tick for Checked, two for Confirmed Today.
- Calendar and Cause List: the week follows the finger. In the Calendar, a tap on a neighbouring month goes there.

### Removed
- Buying credits inside the app: credits are sold on the website only (REQ-118).
- Add By Hand from the Cases list and the Calendar's + menu; Add By Case Number takes its place (REQ-121).
- The Court Check status line on the case page: it is under Details.
- The "Next" line on past hearings: the row above already shows that date.

---

# Before the rule (June 2026)

## 0.2.1 — 2026-06-21 — Legal Notices funnel + polish

`versionName 0.2.1` · `versionCode 4`

### Added — Legal Notices (bidirectional, document-first)

A full client-side Legal Notices feature backed by the real
`tblcase_legal_notices` system (no longer a dead-end consultation blob).

- **Bidirectional model** — Outbound (you send) and Inbound (you received)
  notices, with **threading**: an outbound response nests under the inbound
  root via `parent_notice_id`; the inbound rail is derived from its child's
  status.
- **Notices list** (`NoticesScreen`) — filter (All/Outbound/Inbound/Active/
  Closed with counts), sort (deadline/recent/amount/status), priority
  grouping (Needs you / In progress / Closed), thread-preserving rows.
- **Notice detail** (`NoticeDetailScreen`) — lifecycle tracking rail, ref/
  service-method/tracking facts, response threading, advocate panel,
  contextual footer (Approve & send / Respond / Message advocate).
- **Send-a-notice funnel** (`NewNoticeScreen`) — minimal-typing intake;
  notice type chosen from real `tblcase_notice_types` (never invented),
  AI-assisted extraction for inbound scans.
- **Approval gate** — outbound drafts require explicit client approval
  (`client_approved_at`) before dispatch.
- **Inline document viewing** — PDFs/images stream and render in-app
  (`NoticeDocViewerScreen`, `PdfRenderer`), no download step.
- Backend `customers_api/v1/notices*` (list/types/extract/{id}/approve/
  document), migration 139 (`client_approved_at`). Smoke-tested end-to-end.

### Added — Notifications

In-app notifications feature plus an app-wide header bell. All notice/
home screens now use the shared `AppHeader` (centered logo · back · bell)
instead of per-screen headers.

### Added — Home cards

Agreement Check and Legal Notice cards implemented per the Lexcore design
(correct Material Symbols icons, animations, descriptions under titles).

### Changed — Indian (INR) currency formatting

Claim/amount figures now use lakh/crore digit grouping — e.g.
`₹2,10,000` · `₹69,02,505` · `₹1,00,00,000` — via `money()` /
`indianGrouping()` in `NoticeUi.kt`.

### Changed — Document classification (draft vs final)

The notice Documents section now classifies each file by kind (Draft /
Legal notice / Proof of service / Received notice / Supporting) with
distinct icon, colour and a clear label. A "Legal Notice Document" reads
as a **DRAFT** (amber badge) while the notice is pre-dispatch, and as the
**final notice** once dispatched — keyed off the notice's lifecycle status.

### Fixed

- Fonts (Source Serif 4 / IBM Plex Sans / IBM Plex Mono) now render —
  bundled as static TTFs in `res/font` (the downloadable Google Fonts
  provider was silently falling back without Play Services).
- Corrected corrupted `LlColor` tokens (claret mid/soft/border).
- Send-a-notice problem cards: selecting one no longer selects all (keyed
  on `selectedProblemKey`).
- Swept unused icon imports across the notices feature.

## 2026-06-10 — Digital Office cabin queue (waitroom)

### Added — Waitroom data + Home banner + action sheet

Clients can now wait in a busy advocate's queue (free) and pay only when
they reach the head and get a 5-minute prompt window. Three new files
plus integrations on Home.

- **`DoModels`** — `DoWaitroomStatus` enum + `DoWaitroomRow` data class.
- **`DoRepository`** — `listWaitroom / joinWaitroom / leaveWaitroom`.
  Returns structured failures via a typed `AdvocateBusyJoinQueue` exception
  so the caller can route into the queue path instead of surfacing a
  generic error.
- **`DoWaitroomViewModel`** — Activity-scoped (`sharedDoWaitroomViewModel`)
  so the home banner and the action sheet stay in lockstep. 15s polling
  fallback (no Pusher Channels dependency); optimistic merge on join.
  `bookDirectly: SharedFlow<Int>` for the `cabin_free` race so the screen
  routes the user straight into booking instead of queueing behind no one.
- **`DoWaitroomBanner`** — sticky banner above the existing
  `LiveSessionBanner` slot. Two visual states:
  - **PROMPTED** — loud emerald card with live mm:ss countdown.
  - **WAITING** — neutral blue card, position + ETA, "tap to manage" hint.
- **`DoWaitroomSheet`** — modal bottom sheet. Prompted state: primary
  "Pay & start intake" routes into the existing DoIntake flow with the
  advocate id; secondary "Forfeit slot & leave queue". Waiting state:
  primary "Leave queue".
- **`HomeScreen`** integration: banner injected, sheet shown on tap,
  `Toast` for non-fatal events (joined queue, left queue, errors), new
  `onStartDoSessionWith(advocateId)` callback wired in `NavGraph`.

### Added — In-app path to JOIN a queue

Previously, hitting Walk-in when all counsel were busy showed a dead-end
error. Now:

- **`DoIntakeViewModel`** detects the server's
  `code=advocate_busy, action=join_waitroom` signal (typed
  `AdvocateBusyJoinQueue` from the repo) and emits a new
  `DoIntakeEvent.OfferJoinQueue(advocateStaffId, advocateName)`.
- **`DoIntakeScreen`** surfaces it as a long-duration snackbar with a
  **"Join queue"** action. Accept → `waitroomVm.join(advId)` →
  optimistic merge → snackbar banner is visible on Home immediately
  via `onBack()`.
- **`DoIntakeViewModel.load()`** no longer silently substitutes a
  different advocate when the user-targeted one is busy. The explicit
  pick is honoured; busy state engages the queue path on submit.

### Added — Queue-aware home roster

`ChamberAdvocate` model now carries `queueCount` + `etaMinutes`. The
home `DigitalOfficeRoster` and `DigitalOfficeHero` cards display the busy
line as e.g. *"Adv. So-and-so · busy · 2 waiting · ~14 min"*. Server
`/customers_api/v1/dashboard/chamber` returns the same fields per advocate.

### Added — Cabin queue endpoints (mobile contract)

Routed under `/customers_api/v1/digital_office/`:

| Verb | Path                  | Purpose |
|------|-----------------------|---------|
| GET  | `/waitroom`           | Caller's active queue rows across advocates |
| POST | `/waitroom/join`      | Body `advocate_staff_id`; returns row or `cabin_free` code |
| POST | `/waitroom/leave`     | Body `waitroom_id` |

`POST /sessions` now enforces the cabin/queue gate: cabin busy + no
prompted row → `{code:advocate_busy, action:join_waitroom}`. On payment
success the server marks the caller's prompted row as `promoted`.

### Fixed — `session_id` decimal corruption (URL routing)

Moshi parses naked JSON numbers as `Double`, so the server's
`"session_id":23` arrived as `Double(23.0)` and `toString()` produced
`"23.0"`. The next call to `/sessions/23.0/intake` then fell through to
the `POST /sessions` collection handler and 422'd with a misleading
*"advocate_staff_id is required"* message.

`DoRepository.kt` now has two coercion helpers — `Any?.asIntString()` and
`Any?.asIntOrZero() / asIntOrNull()` — applied wherever a JSON-decoded id
flows back into a URL path or into a model: `startSession`, `submitIntake`,
`parseSession` (id, appointmentId, consultationId, advocate.staffId), and
`parseWaitroomRow` (every int field).

### Fixed — "Join now" silent no-op on the live banner

When `meetLink` AND `consultationId` were both null (Meet not generated
yet — common when intake hadn't completed) the button click was dropped
silently. Now three-tier:

1. `meetLink` present → launch Meet (wrapped in `try/catch
   ActivityNotFoundException` with a Toast fallback).
2. `consultationId` present → open consultation detail.
3. Neither → Toast *"Your session isn't ready yet — opening Digital Office."*
   + route via `onOpenDigitalOffice` so the user lands somewhere actionable.

### Removed — Dead 402 (`onboarding_required`) branch

`DoIntakeViewModel.friendly()` no longer maps HTTP 402 since the server
side dropped the onboarding gate. Harmless dead code; cleaned for clarity.

### Notes

- No Pusher Channels (websocket) dependency on the client app — relies on
  Pusher Beams push to interest `contact-{id}` for the "your turn" cue,
  plus 15 s polling while the app is foregrounded.
- Realtime delivery from server publishes on `do-client-{clientId}` channel
  for any web client that's also open; mobile uses the push + poll combo.

### Known gaps / next session

Advocate ↔ client state sync needs a coherence pass:

- Optimistic merge on join may briefly desynchronise with the next poll.
- Countdown drift if app is backgrounded mid-prompt — UI ticks from the
  stale `promptSecondsLeft` until the next poll refreshes it.
- `bookDirectly` SharedFlow uses `tryEmit`; with `replay=0` an emission
  before the collector mounts is lost.
- Push payload should include `prompt_expires_at` so the cold-start UI
  can render an accurate countdown without waiting for the first poll.
