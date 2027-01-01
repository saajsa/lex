# Client App Features

> Part of the Legum Lex Android knowledge base. Verified against: client app 6c069eb, staff app e52a8ca, customers_api 97de5b4, api 9df1506, cases cb0a820 (2026-11-07). One section per feature folder: screens, ViewModels, endpoints, notable behaviour, status and known gaps.

Label shorthand: `[CODE path:line]` means `[CODE lex@6c069eb path:line]`, and `K/` means `app/src/main/java/com/legumlex/client/`. Endpoint names are `ApiService` function names; their HTTP paths are in the endpoint table of the backend contract (common/backend) and in findings `client_app.md` section 5. Paths are relative to `.../customers_api/v1/` unless marked as absolute site URLs.

Cross-cutting gaps that apply to several features are collected in section 21.

## 1. auth

- Screens: `SplashScreen` (REQ-156: bands fold into the monogram, 2.4 s, tap skips, once per process; 900 ms still when animations are off) [CODE K/ui/brand/BandsMonogram.kt], `LoginScreen` + `LoginViewModel` with three views: Choose / Email / Mobile.
- Endpoints: login, loginWithGoogle, googleConfig, otpRequest, otpStatus, otpSms, otpVerify.
- Behaviour:
  - **Superseded 2026-12-29 (REQ-158):** the next two lines describe the old sign-in screen; see auth.md, "The entry window".
  - `googleConfig()["sign_up"]` decides whether newcomers see "Onboard Now" [CODE K/feature/auth/LoginScreen.kt:95-98] [GIT 1830025, 297f7cf 2026-10-24].
  - The Lex Intelligence orb opens the desk (guest mode); "Onboard Now" opens the desk with `account=1` [CODE K/ui/navigation/NavGraph.kt:115-127].
  - `openSite()` opens site pages in the browser [CODE K/feature/auth/LoginScreen.kt:801-809].
  - Debug-only "Sign In as Test Contact" button [CODE K/feature/auth/LoginScreen.kt:190,321-334].
- Status: shipped since step 1 (11ac1ad, 2026-10-19) and redesigned 10-20 [GIT]. Details in auth.md.

## 2. calendar

- `CalendarScreen` with a private `CalendarViewModel` using `HearingsRepository` (hearings, upcomingHearings) [CODE K/feature/calendar/CalendarScreen.kt:68-104].
- Reached from Home's "What's On" next event and from More; no longer a tab (Notices replaced it 2026-10-20).
- 403 maps to a `Denied` state (correct permission handling) [CODE K/feature/calendar/CalendarScreen.kt:80].
- Does not touch the device calendar, although READ/WRITE_CALENDAR are declared.

## 3. cases (Matters / Litigation)

- Screens / VMs: `CasesScreen` + `CasesViewModel`, `CaseDetailScreen` + `CaseDetailViewModel`, `CaseDocViewerScreen`.
- Endpoints: cases, caseTimeline, caseNotices (`GET notices?case_id`), downloadCaseOrderDocument, downloadCaseDocument.
- Behaviour:
  - Case page rebuilt on the staff layout with client-only data (owner: "the staff app uses staff privileges… Don't adopt any such information") [SESSION 3adfe568 2026-10-24T17:58].
  - Tabs Hearings / Docket / Notices / Counsel; court, parties and acts in an info dialog [GIT b6c69ec, 64ed6ab 2026-10-24].
  - REQ-159 (2026-12-29): the Docket lists papers only; an order file missing from `orders[]` shows under Orders On The File (`splitCaseFiles`; `isOrderFile` = `is_order`, else the tag).
  - Orders read "Open Order", never "certified copy" [GIT db13981] [MEMORY feedback_no_certified_copy.md].
  - Document viewer streams to `cacheDir/casedoc` and renders with the platform `PdfRenderer` [CODE K/feature/cases/CaseDocViewerScreen.kt:195,231].
- Known gap: 403 shown as "Your session has expired. Please sign in again." [CODE K/feature/cases/CasesViewModel.kt:57; CaseDetailViewModel.kt:65; CaseDocViewerScreen.kt:258].

## 4. consultations

- Screens / VMs: `ConsultationsScreen` + VM (filter bar, timeline rows; default filter Active, "Awaiting You" last with a pulse [GIT 82eb79a 2026-10-20]); `ConsultationDetailScreen` + VM; `ConversationThreadScreen`; `AttachmentsCard` (upload, ML Kit scan, delete); `CloseConsultationSheet`; `ConsultationActionsMenu`; `AhcDocumentViewerScreen` and `DocFileViewerScreen` (PdfRenderer; `cacheDir/ahc`, `cacheDir/docreq`).
- Per-kind detail bodies in `detail/`: DetailAHC (renders `ahc.AhcDetailBody` via `AhcUiStateMapper`), DetailDocReq, DetailDigital, DetailConverted, DetailGeneral [CODE K/feature/consultations/detail/DetailAHC.kt:55,146].
- Kinds: general, legal_enquiry, agreement_review ("Agreement Check"), legal_notice, document_request, digital_office ("Video Session") [CODE K/feature/consultations/ConsultationModels.kt:18-25].
- Endpoints: consultations (filters id/phase/status/request_status/type/urgent/q/limit/offset/ahc_state/order_pending_first), deleteConsultation, cancelConsultation, consultationLinkage, updateConsultationPreferred, deleteConsultationAttachment, declineDocRequest, downloadAhcDocument, consultationAhc, createConsultation, consultationDocRequests, fulfillDocRequest, downloadDocRequestFile, consultationAttachments, uploadConsultationAttachment, consultationAppointment, sendConsultationReply.
- `ApiError.kt` treats 403 as a permission ("Your account does not include this…"), not a session [CODE K/feature/consultations/ApiError.kt:28-41].
- `createConsultation` is form-encoded and sends no files; attachments go afterwards through `consultations/{id}/attachments` (benign) [CODE customers_api contract, see backend_contract §3.1].
- Client sees only its own text and client-visible notes/messages (server `clientView()`) [SESSION 3adfe568 C18-C19] [GIT customers_api c596f6d].

## 5. desk ("Consult", Lex Intelligence)

- Files: `DeskScreen`, `DeskViewModel`, `DeskData` (`DeskRepository`), `DeskWish`, `TrackSheet`.
- Port of the website drawer `cases/views/public/site/partials/desk_panel.php` [CODE K/feature/desk/DeskScreen.kt:113-123]; replaced the old three-step new-consultation form [CODE K/ui/navigation/NavGraph.kt:291-294] [GIT a5067c1 2026-10-19].
- Flow: question → `deskCheck` reading → clarify → documents → entity / country / phone docks → `deskEnquiry` (multipart) → `deskPay` (fee invoice, opened via `PayActivity.open`) or `deskDiscard` [CODE K/feature/desk/DeskScreen.kt:190].
- Leads: each call switches to `leadDesk*` variants when `SessionRole.isLead` [CODE K/feature/desk/DeskData.kt:111-115].
- Guest mode before sign-in: `guestDesk(turns, device)`, two short messages, keyed by a per-install UUID (SharedPreferences "desk"); Google sign-in renders inside the chat [CODE K/feature/desk/DeskData.kt:117-135]. Owner: > "If I am not signed in, I may be allowed to say 'hi' or 'hello'… limit it to two messages and 140 characters" [SESSION 3adfe568 2026-10-20T17:57].
- **Superseded 2026-12-29 (REQ-158):** opening an account by conversation is removed; the desk's offers and chips open the entry window's sign ups.
- Account opening by conversation (`AccountDesk`): leadOnboardingTurn / Answer / Document / Submit. Server switch `lexon_desk_onboarding` was off on dev and prod at 2026-10-24 [SESSION 3adfe568 C28] [MEMORY project_desk_onboarding.md]. **[Owner decision 2026-11-07, REQ-002]** `lexon_desk_onboarding` is **active on production and under testing**; do not treat it as unused. Dev value is 0.
- Trap (REQ-066, 2026-12-04): `DeskViewModel`'s start `init { go { ... } }` runs inside the constructor (Main.immediate); a signed-in lead's account entry docks before its first suspension, so a property declared below that init was null and `DeskUi.copy` crashed (Onboard Now with `lexon_desk_onboarding` on). The init now sits last in the class; `DeskInitOrderTest` keeps it there. Status: built, not compiled or device-tested.
- Notice tracker: `trackNotice(site + "cases/landing/ajax_track")`, unauthenticated [CODE K/feature/desk/DeskData.kt:325-326].
- "Have an agreement read" goes to `AhcFunnel` (client) or `LeadAhc` (lead).
- Is immersive (no header, no footer).
- Gap to check: since lexon 7f56a67 / digital_office 6fa4525 / cases d62b845 (2026-11-04), fee calls can be refused when no gateway is on, and AI calls can hit a monthly cap; whether the desk shows these server messages is unverified [GIT 2026-11-04] (web_impact §1.B).

## 6. digital_office

- Screens:
  - `DigitalOfficeScreen`: the "office" route, opened from the header icon; port of `digital_office/views/public/chamber_site.php` [CODE K/feature/digital_office/DigitalOfficeScreen.kt:120-133]; polls `dashboardChamber` every 30 s [CODE :161].
  - `DoLandingScreen` + VM (advocate profile).
  - `DoIntakeScreen` + VM (walk-in intake); polls the session every 4 s [CODE K/feature/digital_office/DoIntakeViewModel.kt:275]; fee invoice opened through `PayActivity.open` [CODE DoIntakeScreen.kt:122].
  - `DoWaitroomBanner` / `DoWaitroomSheet` / `DoWaitroomViewModel`: poll every 15 s, pause in the background and on 401 [CODE DoWaitroomViewModel.kt:85-93,176].
  - `VideoLobbyScreen`: pre-call lobby; the call is Google Meet, opened externally [CODE VideoLobbyScreen.kt:65]; requests CAMERA at runtime [CODE VideoLobbyScreen.kt:123].
  - `SelfView`: CameraX preview plus an AudioRecord level meter; nothing is recorded; requests CAMERA and RECORD_AUDIO at runtime [CODE K/feature/digital_office/SelfView.kt:12-14,66-67].
- Endpoints: startDoSession, submitDoIntake, doFeeInvoice, getDoSession, cancelDoSession, getDoWaitroom, joinDoWaitroom, leaveDoWaitroom, consultationDoSession, dashboardChamber.
- `sessions POST` 403 `code=needs_registration` is handled as "not registered for the office" [CODE K/feature/digital_office/DoRepository.kt:200].
- Links to the web `/mylex/office` [CODE K/feature/digital_office/DoModels.kt:106].
- Leads get no Digital Office [CODE K/MainActivity.kt:136-137,166].
- The backend `digital_office/sessions/{id}/pay` (in-app Razorpay for DO) is not used; the app pays the fee invoice instead (backend_contract §3.1).
- Gap: the "private DO channel" of the 11-01 handoff has no client-side code (only the `contact-{id}` Beams interest) [MEMORY project_mobile_handoff_2026_11.md] [ASSUMPTION: server-side or staff-only].

## 7. documents (Vault)

- `VaultScreen` + `VaultWizardViewModel`: wizard Welcome (intent tiles) → Picker → Search → Results.
- Intents: case file, hearing doc, legal notice, consultation doc, agreement, shared with me, search by name [CODE K/feature/documents/VaultWizard.kt:39-47].
- Endpoints: documents(...), downloadDocument (streamed to `cacheDir/docs`, opened through the FileProvider with `ACTION_VIEW`) [CODE K/feature/documents/DocumentsRepository.kt:51; VaultScreen.kt:624].
- 403 handled as "This account does not include these documents" [CODE K/feature/documents/VaultWizard.kt:253-257].
- REQ-159: results show orders under their own "Orders" heading (`documentGroups`).
- Note: files are handed to an external viewer app, which can save or share them (same concern as project files, section 15).

## 8. finance

- Screens / VMs: `InvoicesScreen` + VM (balance card, statement link, rows); `InvoiceDetailScreen` + VM (letterhead, balance hero, inline pay `PayInline`, breakdown, payments).
- Activities: `CheckoutActivity` (+ VM, `PaymentEvents`) in `Checkout.kt`, `PayActivity` (WebView). Full flow in integrations.md.
- `MoneyFormat.kt`: `paymentUrlFor(invoice)` builds `<site>/invoice/{id}/{hash}` [CODE K/feature/finance/MoneyFormat.kt:45-50].
- Endpoints: invoices, invoicePayOptions, invoicePay, invoicePayVerify, invoicePayStatus.
- 403 handled as "Your account does not include billing" [CODE K/feature/finance/InvoicesViewModel.kt:89].
- Invoices read as issuer (Nyay & Co. or Legum Lex) with logo [GIT 551bcb4 2026-10-19].
- INTENDED vs IMPLEMENTED: the 10-19 rule "the app takes no payments" [MEMORY feedback_app_payments_by_invoice.md] was reversed on 11-01; code at HEAD pays in-app [GIT 3ed3b7b, 23776d7, 8772b0d 2026-11-01]. The code is newer.
- Status: built and pushed; Method chooser untested (no dev business with both gateways), Razorpay not re-run after 8772b0d, production gateways were off on 11-01 [SESSION 3adfe568 2026-11-01T21:09 (history_late D9)].
- Gap: paying a plan invoice or notice-fee invoice through the app probably does not trigger plan activation / notice-fee release, because those `invoice_status_changed` handlers live in `cases.php`, which the app API never loads [ASSUMPTION, static reading; web_impact §1.A].

## 9. healthchecks/funnel (Agreement Check for clients)

- `AhcFunnelScreen` / VM / Repository; steps Upload → Reading → Confirm → Payment → Review → Result [CODE K/feature/healthchecks/funnel/AhcFunnelModels.kt:9-16].
- Supporting UI: `ResumeFunnelBanner`, `InProgressHomeBanner`, `DiscardDraftDialog`, `SaveAndExitSheet`, `OnboardingAhcHandoffScreen`.
- Endpoints: ahcCurrent, ahcStart, ahcConfirm, ahcUpload, ahcDeleteUpload, ahcAdvance, ahcPayInit, ahcStatus, ahcAbandon.
- Payment: `PayActivity.open(event.url)` [CODE K/feature/healthchecks/funnel/AhcFunnelScreen.kt:45]; an invoice URL is routed to `CheckoutActivity` (integrations.md).
- Chrome: framedWizard.

## 10. hearings

- ~~`HearingDetailScreen`~~ retired 2026-12-05 (owner, REQ-067 amendment: a hearing has no screen of its own, as on the web's Hearing Timeline). Each row of the case's Hearings tab opens in place (`HearingExpansion`). Since the owner's device review (REQ-067 Amendment 2, 2026-12-05) it shows only the Status (last) and, for a hearing still to come, Add To Calendar; court, room, judge, attendance, instructions and next date are off behind `SHOW_HEARING_DETAILS = false` (with them, the GET hearings/{id} read and its loading/retry lines), and a past hearing with no order shows nothing more. On a concluded row the status mark sits right after the title at 14 dp (was 20 dp at the far right), and the far right holds the hearing's orders as plain document icons (`OrderIcons`: no border, no background, SecondaryText tint, 40 dp touch target with a bounded ripple, contentDescription "Open Order"), side by side, wrapping right-aligned beyond four; no order, nothing there; only orders with their document on file get a button (`orderButtons`); each opens CaseDocViewer kind `order`. Orders On The File keeps `OrderLine`. Tests: `HearingCardTest`. Kept although the web timeline lacks them (already in the app): Add To Calendar; court room, judge, attendance and instructions. `HearingsRepository` calls hearings and upcomingHearings. Status: built, checked on the Android 17 emulator against dev (case 27851).
- Hearing links: `matters/{caseId}?hearing={id}` opens the case at that hearing (expanded, brought into view). The calendar goes there directly. `hearings/d/{hearingId}` and `legumlex://hearing/{id}` (pushes, old ones too) remain as `HearingLinkScreen`, which reads the hearing for its case and replaces itself with that case route (popUpTo inclusive, launchSingleTop); an unknown, refused or another client's hearing (404/403) shows "Hearing Unavailable" with the server's words, Back and Try Again (a 403 is never "session expired"). An opened row shows "Loading the hearing's details…" while it reads, and on failure "The hearing's details could not be loaded." with Try Again; the date row and the orders stay meanwhile. Tests: `HearingRouteTest`.
- Hearing note for the client (REQ-069, 2026-12-05): `client_summary` (string|null, server: only a concluded hearing whose note counsel marked Show To Client) parsed by `clientSummaryOf` (line breaks kept, blank is none) into `HearingRow.clientSummary` (cases?id= hearings rows, no extra request) and `Hearing.clientSummary`. A concluded row shows it under the meta line as a muted paragraph (SecondaryText, 13 sp), 3 lines; opened, the card shows Status then the note in full. No caption. Tests `ClientSummaryTest`. Status: built, not device-tested.
- Counsel tab (REQ-068, 2026-12-05): one or two counsel get a full card each (round 88 dp portrait or initials, salutation, name, designation, Lead/Assisting badge, intro 3 lines with More); three or more get the lead's card (else the first's) and an "Also On Record" list (48 dp portrait, name, designation) whose rows open the card in a sheet. The only action is Message, on the lead's card when the case has an origin consultation. Flat, no gradient; no phone or email (the web case page shows none; Call and Mail wait for REQ-069). Rules in `counselLayout`, `counselMessage`, `counselSalutation` (CaseModels.kt); tests `CounselLayoutTest`. Status: built, not device-tested.
- Hearing orders (REQ-067, 2026-12-05): `CaseOrder.hearingId` (from `hearing_id`, null when absent) and `Hearing.orders` (from hearings/{id} `orders`, empty when absent). `ordersForHearing` pairs by hearing id first, by date only for an order with none; the case's Hearings tab uses it, leftovers stay in Orders On The File. The hearing's opened row shows its orders with the case screen's `OrderLine` (summary, full order, Open Order through CaseDocViewer kind `order`), or "No Orders For This Hearing" once the date has come. Tests: `HearingOrdersTest`. Status: built, not device-tested (the server change is on dev only).
- No hearings list screen; lists live in Calendar and case detail.
- Gap: 403 mapped to "session expired" [CODE K/feature/hearings/HearingDetailViewModel.kt:38].

## 11. home

- `HomeScreen`, `HomeViewModel`, `HomeRepository`, `HomeWorkspaces.kt` (HomeHeader, WorkspaceEntrances tiles Litigation / Projects / Registry, ConsultationFigures), `ActionHub`.
- Parallel load: profile (auth canary), dashboardActionItems, dashboardNextEvent, dashboardChamber, notificationsUnreadCount, workspaces [CODE K/feature/home/HomeRepository.kt:49-75]; plus dismissActionItem, restoreActionItem.
- "What's On" (next event) leads the page; labels say "Services", not "Workspace" [GIT 1f2460a, 6a94364 2026-10-24].
- DO waitroom banner shows on Home [CODE K/feature/home/HomeScreen.kt:337].
- 403 → `denied` state with "does not yet include access" text [CODE K/feature/home/HomeViewModel.kt:147,160].
- Dead: `ActionQueueBlock` (queue moved into Notifications) [CODE K/feature/home/HomeScreen.kt:403].
- Server note: since customers_api eab7c0a (2026-11-05) action items are gated per function (notices / consultations) rather than by `cases` [GIT eab7c0a]; no app change needed.

## 12. lead

Owner, 2026-10-20: "Anyone may sign in with Google; someone the firm has no open account for is a lead" [CODE K/data/auth/SessionRole.kt:5-12].

- **Superseded 2026-12-29 (REQ-158):** `LeadOnboardingScreen` and `OnboardingRepository` are gone; a lead's account is opened in the entry window (`feature/signup`, auth.md). What follows about them is history.
- Screens: `LeadHomeScreen`, `LeadEnquiriesScreen`, `LeadThreadScreen`, `LeadMoreScreen` (sign-out only), `LeadAhcScreen`, `LeadOnboardingScreen` (files `LeadScreens.kt`, `LeadData.kt`, `LeadAhc.kt`, `LeadOnboarding.kt`).
- `LeadRepository` calls website funnel endpoints by **absolute URL** with the lead JWT: `lexon/api/funnel/my_sessions`, `thread/{hash}`, `thread/{hash}/reply` [CODE K/feature/lead/LeadData.kt:49-102].
- `LeadAhc`: `lexon/api/funnel/details/ahc`, `start/ahc`, `consent/{hash}`, `intake/{hash}`, then pays at `cases/landing/lead_pay/{hash}` inside `PayActivity` (WebView, not Checkout) [CODE K/feature/lead/LeadAhc.kt:58-156].
- **Superseded 2026-12-29 (REQ-158):** `LeadOnboardingScreen` and `OnboardingRepository` are gone; a lead's account is opened in the entry window (`feature/signup`, auth.md). What follows about them is history.
- `OnboardingRepository`: 6-step WizardFrame Type, Files, Details, Address, Contact, Confirm [CODE K/feature/lead/LeadOnboarding.kt:189]; endpoints `lead/onboarding`, begin, document (X-Long-Call, 120 s), remove, review, submit, discard, reopen, phone/{step}.
- Rejected registrations can be fixed and resubmitted; approval is detected on ON_RESUME / pull-to-refresh and at launch via `lead/me` [GIT 743ea87 2026-10-23] (auth.md).
- Status: lead token check is stored-token equality on the server, so the 11-04 key change did not affect leads (backend_contract §4.5).

## 13. more

- `MoreScreen`: rows grouped Mylex-style (file, consultations, litigation extras, account); ends with Sign Out [CODE K/feature/more/MoreScreen.kt:65-71].
- Sign-out: `AuthRepository.signOut()` then Login with `popUpTo(0)` [CODE K/ui/navigation/NavGraph.kt:352-380].

## 14. notices

- Screens / VMs: `NoticesScreen` (filters, sort), `NoticeDetailScreen` (tracker layout, approve footer), `NoticeDocViewerScreen` + VM (`cacheDir/noticedoc`, PdfRenderer), `NoticesRepository`, `NoticesViewModel`, `NoticeDetailViewModel`.
- Endpoints: notices, notice, approveNotice (`PUT notices/{id}/approve`), downloadNoticeDocument.
- No notice creation in the app; the API also refuses it (403 `not_permitted`) [GIT customers_api adac96d 2026-10-20] [MEMORY feedback_client_app_scope.md]. Owner: > "This is a client app. The client app should not be able to create legal notices" [SESSION 3adfe568 2026-10-20T05:08].
- 403 on list → `NO_ACCESS` (screens hide) [CODE K/feature/notices/NoticesViewModel.kt:13,133,181]; but some paths still map 401 and 403 to "session expired" [CODE K/feature/notices/NoticesViewModel.kt:194; NoticeDocViewerScreen.kt:231].
- Not caught up with the backend (2026-11-05 to 11-07): pay-first notices (`fee {state, amount, invoice_id, pay_url, held}`, "Awaiting Payment", next_step text) and a possible 409 from approve are not read by the app [GIT customers_api e68688b, 97de5b4]. Probably inert over HTTP today because `cases_fee_helper.php` is not loaded headlessly [ASSUMPTION, backend_contract §4.3].

## 15. notifications

- `NotificationsScreen` / VM / Repository with its own header (back, title, mark all read).
- Endpoints: notifications, markNotificationRead, markAllNotificationsRead.
- Content is firm announcements plus the "Requires Your Attention" / action queue [GIT 751b1b9 2026-10-19] [SESSION 3adfe568 C18-C20].
- Tap routing: action item → `openActionItem`; `consultation/{id}` link → ConsultationDetail; ATTENTION → Consultations tab [CODE K/ui/navigation/NavGraph.kt:246-266].

## 16. profile

- `ProfileScreen` / VM / Repository, `ProfileHub`, `Accounts.kt`.
- Name, email and phone are read-only; one verified mobile number per person via `profilePhone(step = request|status|sms|verify|updates|remove)` [CODE K/data/api/ApiService.kt:88-98] [MEMORY project_one_mobile_number.md].
- Appearance: Follow Phone / Light / Dark (`ThemePrefs`) [CODE K/feature/profile/ProfileScreen.kt:140-148].
- Account switch lives in `Accounts.kt` but is drawn in the header since 6c069eb (auth.md).

## 17. projects

- Screens / VMs: `ProjectsScreen` + VM (folder cards, `FolderCard.kt`, REQ-155: status tab, team and progress beside it, tap opens the project; yellow In Progress, black Finished); `ProjectDetailScreen` + VM (tabs Stages / Tasks / Files / Discussions gated by project `settings`, e.g. `viewDiscussions`) [CODE ProjectDetailViewModel.kt:94]; `ProjectMilestonesScreen`; `ProjectFilesScreen`; `ProjectDiscussionsScreen` ("New Discussion" when `canStart`); `ProjectActivityScreen`; `TaskDetailScreen` + VM (`canComment` nav arg).
- Endpoints: projects, project, projectTasks, projectMilestones, projectFiles, projectActivity, task, postTaskComment, createProjectTask, uploadProjectFile, downloadProjectFile (to `cacheDir/proj_*` / `projfile_*`), projectDiscussions, projectDiscussion, startProjectDiscussion, postDiscussionComment.
- Not read-only any more: comments, task creation, uploads and new discussions exist [GIT 18f17be 2026-10-25]. Project Types stage tracker and "Needs You" [GIT 55368c3 2026-10-24].
- Known gap (web moved on 2026-11-03): project files are view-only for clients on the web; the API now flags rows `view_only: true`, sends `X-Lex-View-Only: 1` and `Cache-Control: no-store`, refuses `?download`, and gates on the Files tab [GIT customers_api e6eb3e1]. The app ignores all of these and hands the cached file to an external app via `ACTION_VIEW` with `FLAG_GRANT_READ_URI_PERMISSION` [CODE K/feature/projects/ProjectFilesScreen.kt:144-156,385-390]. INTENDED (owner rule on web): view only, no download. IMPLEMENTED (app): the receiving app can save or share.
- Server rule change 2026-11-03: project members / task assignees are any active staff, not only the client's counsel [GIT cases c8c0813]; the client app shows what the server returns.

## 18. registry

- `RegistryScreen`, `RegistryAgreementScreen`; `RegistryData` (Repository, `RegistryViewModel`, `RegistryAgreementViewModel`).
- Read-only mirror of `/mylex/register` [CODE K/feature/registry/RegistryScreens.kt:51-55]. Endpoints: registry, registryAgreement.
- Reached from the Registry workspace tile. Owner (staff app context, 10-26): > "Do not implement the registry yet." [SESSION 3adfe568 2026-10-26T19:21]; registry notifications open the web.

## 19. scanner

- `rememberDocumentScannerLauncher`: thin ML Kit `GmsDocumentScanner` binding returning a PDF Uri [CODE K/feature/scanner/DocumentScanner.kt:17-27].
- Used by `AttachmentsCard`, the desk's account documents and `LeadOnboarding`.

## 20. ahc/ (root package, Agreement Check result kit)

- `AhcDetailScreen` / `AhcDetailBody`, components (Closure, Countdown, FeatureCards, Primitives `LlCard`…, Signal components), `model/AhcModels`, own `theme/Tokens.kt` (`LlColor`) and `Type.kt`, `Previews.kt` (@Preview gallery), `SampleData.kt`.
- Used by consultations `DetailAHC` through `AhcUiStateMapper` [CODE K/feature/consultations/detail/DetailAHC.kt:55,146].
- Its tokens leak into InvoiceDetail and Projects screens, so two token systems coexist (architecture.md section 2).
- Push `route=ahc` adds progress / "View report" / Reply actions but has no deep link (integrations.md).

## 20a. board/ (Counsel workspace, REQ-008, built 2026-11-07 to 11-08; committed from lex 603eaad 2026-11-08, gap fixes lex 08b9dc4 2026-11-10, audit fixes lex 3ecc52f/86dadcb 2026-11-10)

- **High Court, Included, Not confirmed yet, Turn On Checks (REQ-144, built 2026-12-26):** `BoardHighCourt.kt`. Add By Case Number asks District Courts or High Court only when `GET board/high_court` is on (404: District Courts as before; any other failure shows Try Again, unless a paid lookup is waiting; the find price line adds "even if you don't add it" unless included). The High Court uses the district wizard (`DistrictWizard(hc=...)`: Number, Type, Check, Add) with `case_number/suggest?high=1`; a server ignoring it gets its types from `board/high_court` (`hcSuggest`). A High Court case page shows the server's `high_court` block and orders; no Update From Court. Lists use `date_text`; `date_unconfirmed` shows "Not confirmed yet"; `price`, `actions.read` give Included or the credits; `POST board/plan/checks`. All fields optional. Unit tests `HighCourtTest`; pictures by Robolectric from the contract's examples; not run against a server or a phone.

- **Workspace switch:** `BoardHub` (singleton, cleared in `AuthRepository.forget()` and `switchedTo()`) asks `GET board/summary` once the profile is read. 200 with `counsel: true` (`isCounsel(access)`) turns the whole app into the Counsel workspace: Home becomes Today, the header shows "Legum Lex / COUNSEL", a credits chip, a Sign Out symbol button (confirm dialog, then Login) and the profile circle (opens Profile). The bar is Today, the gold animated Print button in the notch, Credits and Upgrade (`counselTabs`, `LegumBottomBar(counsel = true)`). 404 `board_off`, 403 or `counsel: false` keeps the normal client app.
- **Home (`CounselHome.kt`, `CounselScore.kt`; REQ-090, the web's Home v3, canvas "Home v3"), the first tab:** from `GET board/home`. Top to bottom: the profile card (below); the four tiles (Diary opens the cases list, This Month opens the Calendar, Dates Caught and Disposed are plain; two rows of two); then nothing more: the Specialty Trait ring now lives inside the profile card (REQ-095, 2026-12-10). No greeting, live eCourts line or figure strip (owner, REQ-090 amendment 1: the profile card is the greeting). While `first_steps` shows, only the profile card and the first steps appear. Parsing is tolerant: missing analytics reads as forming with no case read. The profile card (REQ-094, the web's ink card: white on black, no Level chip, no Credits; gold initials disc (no photo in the API) beside the "Adv." name, the trade (`analytics.specialty.trade`, only when not forming) and the first district on separate lines; a row of 12 ticks with one gold tick as the divider; "Enrolment" label over the large light enrolment number, then "Bar Council of X" and "N years at the Bar" in full-strength text; then icon rows for chambers, email, mobile, courts and districts; a ^ folds the icon rows and the choice is kept in SharedPreferences `counsel_home`; `councilLine`, `yearsLine`, `profileSubs`). [Superseded 2026-12-25, REQ-140: nothing is edited on the card, its last line is one District, and it starts closed; see "Home profile card" below.] Specialty Trait (REQ-095, mockup B2: the ring joins the profile card; the separate card and its round arrow to Cases are gone): the ring is 120 dp on the card's right edge below the name row (104 dp, enrolment number 24 sp, when the card is under 340 dp wide, as at 360 dp: `ringSizeDp`, `enrolmentSp`), card padding 20, off ticks white at 20 percent, the sentence (`lean.sentence`, then `lean.title`, then "Your practice"; `ringHeading`) under it, right-aligned, 16 sp weight 500, its key word (`splitKeyWord`: people, justice, injustice, both sides; none otherwise) on a gold marker (4 dp radius, 8 dp side padding, inline content). A null `lean` leaves the left column only (no ring, no sentence, shorter card). a 40-tick ring (REQ-091 Amendment 1, the owner's "40-tick ring"; ticks 70 to 90 dp, 5 dp round, from the top clockwise, drawn in a 200-unit box scaled to the ring size). `tickOwners` shares the 40 ticks among the `analytics.specialty.mix` rows (largest first) as the web's `board_trait_ticks`: floor(share x 40 / 100), at least one for a share of 3 or more (none under), the rest of floor(sum x 40 / 100) to the largest remainders; ticks left over are the off colour. `tickColour`: civil in the ink steps, criminal in the gold steps by rank within the side, `both` alternating ink and gold tick by tick, anything else muted. No percentages anywhere (REQ-091 Amendment 2). The centre at rest reads `lean.score` (REQ-094, the winner's whole number out of 10): "N" large and light, "/10" small and muted, nothing else; no score or a null `lean` leaves it empty. The score counts up once on first show on the ring's own clock (`countUp`, a pure function; none under reduced motion). The winning side's ticks (`isWinningRow`: row side equals `lean.side`) reach further in (inner radius 65 against 70, `tickInner`). Tapping or long-pressing a segment (`hitTick`, by angle and radius) shows the kind's name over its percentage in the centre (the score fades out), lifts the segment 3 dp along its ticks and dims the rest to 30 percent, one easing over 200 ms (snap under reduced motion); a tap elsewhere restores. The ring is one accessibility element ("Your practice puts people first, score 7 out of 10") with a custom action per segment; ticks appear 18 ms apart (400 ms fades), none under reduced motion, nothing loops. Pure functions and tests in `CounselScore.kt` / `CounselScoreTest.kt`. Status: built, unit-tested, not exercised on a device. The old index, band, pills row and confidence notes are gone (the data stays in the API). Reduced motion (animator scale 0) stops every animation including the dot. This Week, Needs Your Eye, Saturation, Your Account and the web's top-right Ongoing / On The Check tick rows are not on the phone (REQ-090 scope); REQ-094 found no counterpart for them.
- **Calendar (`CounselToday.kt` `CalendarPage`, `CounselCalendar.kt`; canvas 6a; it was Today), the second tab:** months across the top (tap for the date picker), a Sunday-to-Saturday week with the chosen day as a black pill and a dot where `board/days` counts listings (swipe for the next week), then a black sheet with the day's heading and count (no Print on it) and the day's cases from `board/day` as a timeline: case number, parties with a small outlined VS, `judge_line`, `court_line`, full text. A case whose date needs a look is the light card with the two answer buttons. Search (any case, any date) and Add (CNR, Import, Export) stay at the foot. [Superseded 2026-11-10 (lex 3ecc52f): see §20c] The chosen day is kept in `BoardHub.chosen`.
- **Bar:** Home · Calendar · [Print] · Credits · Upgrade. Print prints the day chosen on the Calendar (today until one is chosen).
- **Upgrade (`UpgradeScreen.kt`, canvas 9b, UpgradePlatform):** "light the way": it opens dark (the header, status bar and bar band go dark with it, `UpgradeRoom.dark`); the tagline "Justice, / in plain sight." (Cormorant Garamond, bundled) comes into focus; a cord on the right with a pill (drag down, haptic tick, or tap) lights the room. Then six 2-across tiles (Cases, Hearings, Clients, Documents, Mail, Accounts) rise in with line icons that draw themselves in, "A much bigger journey awaits." in Cormorant italic, COMING SOON typed in tracked capitals after a gold rule with a gold caret, and the Counsel panel slides in; a small switch bottom right puts the light out. Type scales with the height left (k), no links or buttons, nothing collected, everything instant when the animator scale is 0.
- **Import needs a first purchase (REQ-096 A5):** a counsel with trial credits only is refused `import_needs_purchase` on board/import and import/confirm; the Import wizard shows the server's `message` as given (via `boardMessage`; no app wording). Add By CNR, by hand and lookup are unaffected.
- **Dates follow eCourts:** after `import/confirm` the server returns `mismatches[]`; the "Which Date Is Right?" dialog and Needs Your Eye offer "eCourts is right" (`date/accept`) or "Keep my date" (`date/keep`). The app has no free date typing.
- **Credits (`BoardCreditsScreen.kt`):** balance with "eCourts checked" line, spend tiles (today, month, all time), pack carousel with `packLasts` text [Superseded 2026-11-10 (lex 3ecc52f): see §20c], history (20, Show More) [Superseded 2026-11-10: paged, see the 2026-11-10 update below]. Pay first: the cart calls `credits/checkout`, opens the server's `pay_url` in a Custom Tab (androidx.browser, no payment SDK), and on return polls `credits/order` (5 times, 2 s) [Superseded 2026-11-10: one ask per resume plus Check Again, see below] for paid, pending, failed, expired or flagged. A banner shows the outcome; "failed" reads "Nothing was charged. You can try again." [Superseded 2026-11-10 (lex 3ecc52f): see §20c] Money, costs and packs are shown as the server sends them.
- **Icon rule:** actions are symbol buttons with a content description and a long-press tooltip (`IconAction`); long help text sits behind an (i) (`InfoTip`). Dialog buttons stay icon-only for now (Advisor decision).
- **Retired:** the junior views (By Junior, juniors screen), result entry and name/court wizards, the Home tile and More row, `BoardScreen`, `BoardJuniorsScreen`, `BoardHomeTile`, and free date correction. `BoardSheetScreen` (PdfRenderer, Share) takes no junior in the Counsel flow.
- **Workspace memory (cold start):** `BoardHub.expectCounsel` (SharedPreferences `board_workspace`, cleared at sign-out and account switch) opens a known counsel's chrome at once. Only a board/summary refusal (404 or 403) decides No (`decideAccess`): a never-known account on the first refusal, a remembered counsel only after two (one retry after 1.5 s); an unreachable server decides nothing; the profile shortcut is gone; a No is asked again on app resume (at most once a minute). With nothing known the header subtitle and bottom bar stay blank until the server answers (`counselChrome`, `workspaceUnknown`).
- **Weak signal:** each loaded day is saved under `cache/board/` and shown read-only when offline [Corrected 2026-11-10: before lex 08b9dc4 the saved copy was written but never read back; see below]; sheets go to `cache/board/sheets/` (FileProvider path `board`). `"board"` is in `DocCacheDirs`, so sign-out and account switching wipe it.
- **Refusals:** 402 `insufficient_credits` and `premium_paused`, `cap_reached`, `busy`, `ecourts_off` show the server's message; no 402 or 403 maps to "session expired". Dates pin to Asia/Kolkata (`BoardDates`).
- **Debug only:** [Superseded 2026-11-10: now a menu of two accounts, see below] the "Adv (debug)" sign-in button uses `BuildConfig.DEV_ADV_EMAIL` and `DEV_ADV_PASSWORD` from `local.properties` (gitignored), like the test-contact button; it hides when blank, and release builds carry blanks.
- **Tests:** `app/src/test/.../board/` `BoardDatesTest`, `BoardModelsTest`, `CounselTodayTest` (JVM, `testImplementation junit`).
- **Cause List (`BoardSheetScreen`):** day bar (previous, calendar, next, back to today) over `board/sheet?date=`, Print (Android PrintManager) and Share. The format is changed on the web only; an (i) says so. The server's `format.summary` (from `board/day`) shows beside the (i), in the server's words.
- **Case page:** court and bench (`bench`, else the room), Needs Your Eye card (eCourts is right / Keep my date) from `needs_eye` and `ecourts_date`, daily-check switch (`morning_check` through the case edit) [Superseded 2026-11-10 (lex 3ecc52f): see §20c], Remove From Your Diary wording as the web. List filters: All, Listed Today, Tomorrow, Needs Your Eye, Check Off (client-side).
- **Export:** an icon above Your Cases downloads `board/export` as myCases.txt (cache/board/export) and shares it.
- **Date History and Add The CNR:** the case page lists `history` (label and date, newest first); a case with `has_cnr: false` offers a 2-step Add The CNR wizard (`POST board/cases/{id}/cnr`, free, the server's 422 messages shown).
- **Not built:** format wizard and Match My Specimen (web only); pending-purchases list and credits CSV (skipped).

### 20b. 2026-11-10 update: gap fixes (REQ-008 008.D1 and 008.G2; owner "Fix gaps")

Verified at lex@08b9dc4 unless stated. Phone-tested by the Advisor on 2026-11-10 with both dev counsel accounts [SESSION 3adfe568 2026-11-10].

- **Chrome:** `counselChromeFor(access, mode)` decides the Counsel header and bar [CODE K/feature/board/BoardHub.kt:123]; NavGraph shows `CounselHomeScreen` on the Home tab when it is true [CODE K/ui/navigation/NavGraph.kt:245-249]; the bar is `CounselBar` [CODE K/ui/navigation/BottomNav.kt:272]. The workspace chooser greets with the name, or "Welcome" when there is none (`greetingName`) [CODE K/feature/workspace/WorkspaceChoice.kt:65].
- **Home first steps (7g):** shown while `board/home` `first_steps.show`: Bring Your Cases (Import Cases, Add By CNR) and Credits In Hand (trial line or balance line, Buy Credits); the ring is half full once there is a balance [CODE K/feature/board/CounselFirstSteps.kt:77-87] [GIT 5086514 2026-11-09, 77d61e1 2026-11-09].
- **Credits, pay first:** the cart calls `credits/checkout`, stores a `PendingOrder(order, pack, startedAt)` in `cache/board/pending_order.txt` (wiped at sign-out with the rest of `cache/board`), and opens `pay_url` in a Custom Tab [CODE K/feature/board/PendingOrder.kt:6-30; K/feature/board/BoardCreditsScreen.kt:138-149]. The order is asked once on every resume (also after the app was closed) and by a "Check Again" button: no polling loop, no give-up [CODE K/feature/board/BoardCreditsScreen.kt:113-135,265]. [Superseded 2026-11-10 (lex 3ecc52f): see §20c] `orderVerdict()` maps the server status to Paid, Failed (also expired), Flagged or Pending, with the notes `PENDING_NOTE`, `FAILED_NOTE`, `FLAGGED_NOTE` [CODE K/feature/board/PendingOrder.kt:49-58].
- **Credits history:** the first rows come with `board/credits`; reaching the last row reads the next 50 from `credits/history?limit=&offset=` (`{total, items[]}`) until `total` is reached [CODE K/feature/board/BoardCreditsScreen.kt:204-218; K/feature/board/BoardRepository.kt:173; K/feature/board/BoardModels.kt:262].
- **Saved copy of a day:** `dayOrSaved(date)` falls back to the device copy only when the server cannot be reached (offline or 5xx); a refusal (403, 404, 422) is never answered from the copy [CODE K/feature/board/BoardRepository.kt:17,55-66]. Calendar shows "Saved copy from 3:20 PM" (or "9 Nov, 3:20 PM") ". Connect to refresh." [CODE K/feature/board/BoardDates.kt:96-100; K/feature/board/CounselToday.kt:280].
- **Case wizard, dates follow eCourts:** [Superseded 2026-11-10 (lex 3ecc52f): see §20c] on edit, Next Date is read-only for a case with a CNR (`nextDateLocked`), with the help line "Dates follow eCourts. Use Accept eCourts Date or Keep My Date on the case." [CODE K/feature/board/BoardWizards.kt:185-186,254]. The server refuses a changed date on a CNR case with 422 `next_date` and accepts the unchanged date echoed back (see customers-api.md §2.16). Phone check: Save Changes on a CNR case kept the date and raised no flag.
- **Retired calls removed:** juniors, courts, entries and the junior sheet are gone from `ApiService` and the models (the server answers 410 `retired`). Residue: the `BoardSheet` route still carries a `{junior}` path segment ("own") although the screen no longer takes it [CODE K/ui/navigation/Routes.kt:71-77; K/ui/navigation/NavGraph.kt:452].
- **Credit wording:** `creditsLabel(n)` gives "1 credit" / "N credits" with Indian grouping, used in the wizard tick, toasts, Credits notes and First Steps [CODE K/feature/board/BoardDates.kt:17] (found on the phone as "costs 1 credits").
- **Debug only, two dev accounts:** "Adv (debug)" opens a menu: "Counsel · With Cases" (`DEV_ADV_EMAIL`, from `local.properties`, dev account `loop.appadvocate@example.org`) and "Counsel · Empty" (`DEV_ADV_EMPTY_EMAIL`, default `loop.boardadvocate@example.org`); both sign in with `DEV_ADV_PASSWORD` from `local.properties` (never recorded here). An item hides when its email is blank; release builds carry blanks [CODE K/feature/auth/LoginScreen.kt:361-375; app/build.gradle.kts:37-41,104-106,115-116] [GIT 386650e 2026-11-10].
- **Tests (JVM):** `BoardDatesTest`, `BoardModelsTest`, `CounselScoreTest`, `CounselTodayTest`, `DayFallbackTest` (with `NextDateLockTest`), `EnrolmentReviewTest`, `FirstStepsTest`, `PendingOrderTest`, `ScoreDisplayTest`, `WorkspaceTest`, plus `feature/workspace/GreetingTest`; 140 tests green at 08b9dc4 [GIT 08b9dc4 2026-11-10].

### 20c. 2026-11-10 board audit (REQ-008 008.A-A; owner "Now audit the whole board functionality…")

Verified at lex@86dadcb; commits lex 3ecc52f (audit fixes) and 86dadcb (Not This Case note) [GIT 3ecc52f 2026-11-10, 86dadcb 2026-11-10]. Server side board edeae14 / 82b066d, customers_api 0b2f484 (customers-api.md §2.16). Phone-tested by the Advisor on 2026-11-10 with "Counsel · With Cases" [SESSION 3adfe568 2026-11-10].

- **Add By CNR, as the web:** `CnrWizard` steps Find, Add. "Find This Case (4 Credits)" calls `cases/cnr/lookup` (long-call), the found case is shown (court and bench, next date, stage) with the line "Finding this case on eCourts used N credits. Adding it to your diary is free." (the daily-check clause was removed 2026-12-10, REQ-096); "Add To My Diary" calls `cases/cnr/confirm`; "Not This Case" makes no call and shows a neutral note `notThisCaseNote()` ("Nothing was added. The 4 credits used to find it are not returned.") [CODE K/feature/board/BoardWizards.kt:205-228,512; K/data/api/ApiService.kt:912-919]. The one-step `cases/cnr` is no longer called. Phone: lookup → Not This Case charged 4 and added nothing; lookup → Add To My Diary charged 4 once and added the case.
- **Add By Hand:** `HandCaseWizard` (Case: number, petitioner, respondent; Court: court, room, next date by picker) posts `board/cases` without a CNR; refusals on the first step's fields return there [CODE K/feature/board/BoardWizards.kt:295-314]. Reached from the Calendar's "+" menu and the Cases list [CODE K/feature/board/BoardCasesScreen.kt:261]. Phone: CS/09901/2026 added, free.
- **Set Next Date (hand cases only):** `SetDateWizard` (Date, then Confirm with the web's sentence) posts `cases/{id}/date/correct` [CODE K/feature/board/BoardWizards.kt:346; K/data/api/ApiService.kt:923; K/feature/board/BoardCasesScreen.kt:153-154]. Date History marks a `superseded` row "· Replaced" [CODE K/feature/board/BoardCasesScreen.kt:289-291; K/feature/board/BoardModels.kt:82,218]. Phone: 20 → 27 Nov, the 20 Nov row shown as Replaced and stamped (not deleted) on the server.
- **Edit Case removed** (web-first: the web case page has no edit): `CaseWizard` and the typed-CNR "Add A Case" path are gone; kept are the Daily Check switch (sends `morning_check` only), Add The CNR, Add By CNR, Add By Hand, Import. This supersedes the 20b `nextDateLocked` rule.
- **Fetch Again From Court (REQ-051 D4, built 2026-11-25, uncommitted, not yet device-tested):** a long press on any kept order button in the case page's hearing rows (sealed copies too, as the web offers it; also a screen-reader action) opens `RefetchWizard` (About, Confirm; a document with a refresh badge leads both steps). Step 1 is the web's sentence; the price is `credits.costs.order` (`CreditsData.costOrder`), because a kept order lists `cost: 0`. "Fetch Again" posts `board/cases/{id}/orders/{oid}/refetch` (long call); success deletes this device's `order_{case}_{oid}.pdf` so the next open downloads the new copy, moves the balance chip, re-reads the case and toasts "New copy kept. N credits used. Balance: M credits."; a refusal shows the server's message (Buy Credits on `insufficient_credits`) and re-reads the balance (refunds). Tests: `RefetchOrderTest` [CODE K/feature/board/BoardWizards.kt; BoardSymbols.kt OrderButton; BoardRepository.kt orderRefetch].
- **Hand cases:** the CNR row reads "Not yet. This case was added by hand." (`cnrLine`), no Update From Court button; CNR cases show "Update From Court Now (4 Credits)" [CODE K/feature/board/BoardCasesScreen.kt:157,274].
- **Import (`ImportFlow`, Home and Calendar alike):** the preview shows the server's `cost.line` before Confirm; confirm is a long call and is retried once on a timeout, a `repeated: true` reply counting as success; afterwards "N added, M updated… X checked on eCourts just now, Y not checked (your credits did not cover them)", then Which Date Is Right? [CODE K/feature/board/BoardWizards.kt:483; K/data/api/ApiService.kt:872-875; K/feature/board/BoardModels.kt:144,276].
- **Pay first:** `failed` → `NotCompleted` ("Payment not completed. If you did pay, it will be matched and your credits added."), kept and asked about for 3 hours (`FAILED_KEEP_MILLIS`); only `expired` and `cancelled` say nothing was charged; a 404 resolves the order; the banner has Dismiss; Buy is disabled while an order is pending; a missing browser or blank `pay_url` is caught and the order is not stored [CODE K/feature/board/PendingOrder.kt:45,57-58,63-64].
- **How Credits Work (REQ-052, built 2026-11-25, uncommitted):** on the Credits screen before Buy Credits, as on the web: one card of the server's `credits.how_credits_work` points (title, text; the server's Keenicons name ignored), each led by the app's icon by `key` (result: cart, record: book, success: check circle, worth: wallet; `creditTermIcon`). No words in the app; the section is hidden when the field is absent. Tests: `CreditTermsTest`.
- **Credits:** grouped history (`history_rows`, then `credits/history?grouped=1` paging), server pack lines (`lasts`) and "N% bonus" chip (the app's `packLasts` recomputation deleted), "Expiring Next" from `next_lapse` [CODE K/feature/board/BoardCreditsScreen.kt:208-209,256-273; K/data/api/ApiService.kt:959]. Phone: "Morning check, 3 cases", "5% bonus", "Expiring Next: 90 credits, Trial, …".
- **Calendar:** Needs Your Eye card (eCourts Is Right / Keep My Date) from `today.needs_eye`, low-credit banner, "N cases tracked · About N days of checks", short banner "Only X of your Y cases were checked this morning" [CODE K/feature/board/CounselToday.kt:465,481,512-519].
- **Freshness:** Home and Calendar refresh on resume and when the IST date changes; `BoardHub.rollover` moves the chosen day; `BoardHub.applyBalance` updates the header chip after every spend; the case page re-reads the case after the switch and Update From Court so Date History stays [CODE K/feature/board/CounselToday.kt:212; K/feature/board/BoardHub.kt:47,60].
- **Paused counsel:** 403 `paused` marks `BoardHub.paused` and shows `WorkspacePausedScreen` ("Paused, for now.", Sign Out) over the app; the workspaces-status check is the fallback [CODE K/feature/board/BoardHub.kt:29-32,86-98,114; K/MainActivity.kt:338; K/feature/workspace/WorkspaceChoice.kt:231].
- **Robustness:** two-refusal rule on Today; `not_flagged` counts as done; scanner pattern = the server's [CODE K/feature/board/CnrScan.kt:23-24]; WizardFrame Close/Back disabled while saving (all wizards) [CODE K/ui/components/WizardFrame.kt:104,110]; cause-list pages rendered lazily; malformed JSON not "offline"; saved-copy time in IST; debug Empty item hidden without a password.
- **Copy:** Title Case labels, "Cause List" for "Sheet", "Update From Court Now", "eCourts is right: its date is used", units on every cost.
- **Tests (JVM):** new `BoardAuditTest` plus the existing board suites; build and unit tests green at 86dadcb [GIT 86dadcb 2026-11-10].

## 21. Cross-cutting gaps (all features)

| Gap | Where | Evidence |
|---|---|---|
| 403 handled inconsistently: some screens treat it as permission (Calendar, Consultations `ApiError`, Vault, Invoices, Home, Notices list), others as "session expired" (Cases, CaseDetail, CaseDocViewer, HearingDetail, Notices detail path, NoticeDocViewer) | per-VM `when (code)` | [CODE grep "403" at 6c069eb] |
| `code: view_only` (403) never read; no view-only mode (actions not hidden) | all write screens | [CODE grep, no hits] [GIT customers_api 3cbc2a5 2026-11-05]; server check probably inert headlessly [ASSUMPTION, backend_contract §4.3] |
| HTTP 402 `plan_limit` not handled (no endpoint returns it yet) | n/a | web_impact §1.B |
| Notice fee / "Awaiting Payment" fields unread | notices | [GIT customers_api 97de5b4] |
| Files opened in external apps (Vault, Project files) | documents, projects | [CODE VaultScreen.kt:624; ProjectFilesScreen.kt:388] |
| No display casing helper (`TextCase`) in the client app (staff app has one) | all | [SESSION 3adfe568 (history_late §5)] |
| Parity candidates from the web after 11-01 (project from consultation, link invoices to project, task templates, stages on calendar) | projects | web_impact §3 item 12 |

## Open questions

- Should Vault downloads follow the same view-only rule as project files? No owner rule found for the Vault [ASSUMPTION].
- Exact refusal shapes for funnel / Chamber fees with no gateway on, and for the AI monthly cap, and whether the desk and funnel screens show them (not verified).
- Whether the remaining "old-style" detail screens noted on 10-19 have all been redone (history_early §5 leaves it unclear).

## Counsel registration and workspaces (REQ-010, built 2026-11-09; committed lex 954a106 2026-11-09)

- **Sign up (REQ-158 step B, 2026-12-29):** inside the entry window, see auth.md. It supersedes the dark door, the `counsel/register` routes, `CounselWizard` and `DebugLeadShortcut` (all removed); older lines below that name them are history. Screens as the web window: Google, Enrolment with the roll card, Where you practise, Mobile, Code, Confirm, workspace open, Verify Now or Later. `EnrolmentBlocks.kt` UI is now used by `AddCounsel` only.
- **Which side opens (REQ-183):** `feature/workspace/`. The sign-in sends `door` (client | counsel, the side of the entry window); the answer's `open` (portal | counsel | none_yet) decides, and `TokenStore` keeps it until sign-out (`sideAtSignIn`, `opening`). A server without `open`: the door and the workspaces list. A kept side that cannot be entered opens the other with a note. "Where to today?" only for a sign-in from before REQ-183 that holds both, once. Switching: one row in the Profile's Workspaces card. In Portal mode the board is not asked.
- **Add / Remove Counsel Workspace:** Profile "Workspaces" card (server `status`, `note`, `can_add`, `can_remove`; Fix And Resubmit when rejected); wizard `counsel/add` (Certificate, Details, Confirm) over `workspace*`; Remove over `workspace/remove` with the server's refusal shown.
- **Workspace changes while open:** on resume `syncWorkspaces` compares the list: Counsel gone moves a person in it to the Portal with a note; Counsel added is only a note. A board refusal in Counsel mode (two refusals) moves to the Portal with the server's message.
- **Push:** `data.workspace` (client | counsel). A push for a workspace not held is dropped; a tap opens in that workspace (cold start: no question; warm and in the other one: switches with a note).
- **Uploads (counsel flows):** the picked file is kept so "Try Again With The Same File" needs no re-pick; sending progress then reading; offline says so and that details are kept.
- **Two stages (REQ-116, built 2026-12-17, uncommitted):** no PAN anywhere in the counsel flow. Register As Counsel steps: Details, Mobile, Confirm, then an optional Certificate (`CertificatePanel`, Add Later); Add Counsel Workspace: Details, Confirm, Certificate. The workspace opens on Confirm; the certificate is then `workspace/certificate` (upload, `/send`, `/remove`; `Verification.kt`). `account.state` unverified | in_review | verified drives: Credit banner Add Certificate, First Steps pill and paid-action chip ("Verify To Unlock" opens the certificate sheet, `VerifyBus`/`VerifyHost`; "Verification In Review"), the paywall's Add Certificate on `verify_required`/`pending_approval`. `VerifiedMark` (own scalloped rosette, brand yellow, black check) follows the name on the Counsel header profile card and Profile's Counsel row, only when state is verified; tap says "Verified Advocate". Never on Nyay counsel names.
- **Certificate and PAN (REQ-116 A4, built 2026-12-18, uncommitted):** supersedes "no PAN anywhere". Register As Counsel Details carries "PAN (Optional)" (locked when read from the card); Add Counsel carries it only when review `pan_asked`; both send `pan_number` only when typed, checked with the server's regex (`panProblem`). The Verify sheet (`CertificatePanel`): server title with its message behind (i), a Checklist ("1 of 2"; certificate On File / In Review / Not Accepted / Needed, PAN On File / Needed; `checklist()`), the PAN field when none is on file (sent as `pan_number` on `/send`, alone allowed when the certificate is on file; 422 `pan`/`pan_taken` shown on the field), the PAN shown masked when the server sends a string. "Not Accepted" is read as the web reads it (message contains "was not accepted"). Notice strip title and action say what is missing from `account.needs` (`verifyTitle`, `verifyAction`: Add Certificate / Add PAN / Add Certificate And PAN). A rejected certificate arrives as `unverified`, so the account stays open and Verify is offered. Tests: `VerifyPanTest`.
- Design gap: 10a shows figures on the cards; the workspaces answer has none, so the cards carry fixed lines only.

## Demo sessions (REQ-055, built 2026-11-26, uncommitted; contract in REQ-055 "Contract for the demo build")
- `demo: true` (and `demo_note`) in the data of a sign-in (password, Google, mobile code) is kept with the session (TokenStore `demo`, `demo_note`, cleared on sign-out) and puts `DemoSession` on: a one-line banner under the header on every screen with the header (`DemoBanner`; the server's `demo_note`, else "Demo. Nothing here is real."). The app does not call `authentication/me`; a restored session uses the stored mark.
- Feedback, demo only (owner, 26 Nov: "Add a floating button instead."): a 48dp round button (Outlined.Feedback, card colour, border, light shadow) bottom-right on every screen with the tab bar (`FeedbackFab`, placed in MainActivity), 12dp above the tab bar (or the counsel bar's zone) and above a screen's own bottom bar (consultation reply box, thread composer, hearing sticky actions report their height with `Modifier.liftsFeedbackFab()`); hidden while the keyboard is open and on routes without the tab bar (sign-in, wizards, full-screen viewers, the desk). It opens a sheet "Feedback": Send Feedback (`FeedbackWizard`) and Feedback On Google Play. Profile no longer has the Feedback card.
- Send Feedback (`FeedbackWizard`): Your Message (1–4000) then an optional Screenshot from Photos (JPEG, longest side 1600 px, at most 5 MB), multipart `POST app/feedback` with screen, app_version, version_code, os, device; the server's message as a toast; refusals in the server's words, draft kept.
- Error reports (`ErrorReports`, installed in `LegumLexApp`): only while the last sign-in was a demo one (`app_errors` prefs `demo_host`, kept across sign-out; a non-demo sign-in deletes any waiting). An uncaught exception is saved to `filesDir/app_errors/<uuid>.json` (message 500, stack 16 KB; at most 10, a week) and the app crashes as before; the next launch posts them to `POST app/errors` without the sign-in (X-Skip-Auth, so a stale token never signs anyone out) and deletes the accepted ids.
- Sign-in on the demo: when google_config answers `demo: true`, or the build is `TARGET == "demo"` (`demoSignIn`), the screen opens on email and password with no Back to the mobile form, no Email/Google buttons on the card and no Lex orb (its hint and texture included). A debug build pointed at a demo host relies on google_config, so the mobile form shows until it answers.
- Profile, mobile card: when no code can be sent, `mobile.unavailable_note` (demo only) is shown in place of the app's "Verification codes cannot be sent at present…" (`mobileUnavailableLine`).
- Feedback On Google Play (the Feedback sheet): opens the app's Play listing (market://details?id=… in the Play Store app, else the https page), where a closed tester's feedback reaches the developer privately (Play Console, Ratings and reviews > Testing feedback); a toast when neither opens (`openPlayListing`). No In-App Review API.
- Tests: `DemoBuildTest`, `DemoSignInTest`, `DemoMobileNoteTest`, `PlayListingTest`, `FeedbackFabTest`.

## Phone-test defects (REQ-072, app part, built 2026-12-05, owner-approved, uncommitted)
- Refusals (D1): `ApiError.apiError()` drops a server `message`/`error` that is a language key (`looksLikeLanguageKey`: lower case words joined by underscores, no spaces), so `friendlyMessage` falls back to its own sentence; `Throwable.isNoAccess()` is a 403. A 403 on a list is a gated state, never an error with Try Again: Consultations (`SessionsUiState.NoAccess`, "Consultations Unavailable", `CONSULTATIONS_NO_ACCESS`), Projects (`ProjectsUiState.NoAccess`, "Projects Unavailable"), Register (`REGISTRY_NO_ACCESS`, "Register Unavailable"), as Notices (`NO_ACCESS`). The client app has no Estimates screen (Home reads estimates in its bundle). The new server code `no_permission` needs nothing extra: the status (403) decides.
- Stat cards (D2): `StatCard`'s figure is one line and shrinks by 10% steps (to 12 sp) until it fits.
- Home What's On chip (D3): `todayChipLabel` (HomeModels.kt): "In N Min" in the last hour, "Now" only inside the window (appointment: its end, else its duration, else an hour; hearing: two hours from its listed time), "Earlier Today" after it, "Today" for an event with no time.
- Waiting-room banner (D4): "Send your request: mm:ss left"; once the timer runs out, "Your turn has passed. Open to see the queue." (no countdown).
- Project card (compact): the status ("On Hold") is not repeated when the stage chip already says it (the server's chip is the status for a held, stopped or closed typed project; code, not data).
- 403 is never "session expired" any more: Matters list is gated (`CasesUiState.NoAccess`, "Matters Unavailable"); case detail, the case and notice document viewers and a notice reply show the server's message (`apiError().message`) or their own access sentence. Supersedes the 403 row in section 21.
- Waiting-room sheet: at 0 the large line reads "Your turn has passed" (no 0:00). The banner's line is the pure `turnLine` (DoWaitroomBanner.kt).
- Consultations rail (D6): the "N days" pill between rows (`gapLabel`, the gap to the next row's date) is removed with its `TimelineEntry.gapToNext` parameter: it named no subject and carried nothing a client acts on.
- Copy: every user-facing em dash is gone (colons, full stops or brackets instead), including the Agreement Check funnel, notice labels ("Draft For Your Review", "Deadline: Soonest First"), project empty states and task detail. Bare "—" placeholders for an empty value stay; code comments and a log line are untouched.
- Consultation counts (D5): `SmartSections.open` (Awaiting You + Active + Scheduled) and `.resolved` (converted + closed: Closed, Resolved, Released, Cancelled, Rejected, converted) are Home's definitions; the screen's figures read Consultations / Awaiting You / Active (= open) / Resolved, as Home's Consultations / Active / Resolved. The bands below are unchanged. Total relies on the server leaving out client_visible=0 rows.
- A video session's status after its hour comes from the server status only: the old clock rule (more than 60 minutes past start = Completed, from the 2026-10-19 import d0822cf, no recorded decision; the portal's consult_pill is status-only) is removed. Before and during its hour it is still Scheduled / Live Now (`deriveStatus`, now internal for tests).
- Status parity with the portal's `Mylex_model::consult_resolved`: a raw status Rejected is Declined; Responded, Answered or Completed is Completed (resolved). Checked on dev C1 (client 1095544) on 2026-12-05: 11 released rows, 5 resolved, 6 open, as the server's dashboard/workspaces.
- Digital Office refused (D1b, server 2026-12-05): a 403 from dashboard/chamber sets `HomeData.officeDenied` and the Home header hides the office button; a 403 from digital_office/waitroom empties the banner and stops polling like a 401. Other Digital Office screens show the server's sentence. The app never calls dashboard/balance.
- Documents: the list (`documents`) is flat; the server leaves out a hidden consultation's files, nothing to do in the app.
- Second phone walk (Amendment 1, 2026-12-05):
  - W2-1: a video session's hint goes by the calendar (`sessionHint`): live now, under an hour, "Session today" (same date), "Session tomorrow" (next date), else nothing.
  - W2-3: a prompted turn whose window has run out (the server may still say `prompted` until its sweep) shows "TURN PASSED" on the banner and the sheet, "Your turn has passed", a note without "If the window expires", no Send Your Request, and Leave The Queue in place of Give Up My Turn (`promptCopy`).
  - W2-4: the register's "They are your ..." line is left out for counterparty type "Other".
  - W2-5: the Documents consultation picker names consultations by `displayTitle()`, as the list does.
  - W2-6: the project header says "Milestone Due ..." when the date is the next milestone's.
  - W2-7: Home's consultation figures show only when dashboard/workspaces `consultations_offered` is true; absent (older server) keeps them shown.
- Tests: `TodayChipTest`, `LanguageKeyTest`, `TurnLineTest`, `ConsultationCountsTest`, `SessionHintTest`, `ConsultationsOfferedTest`.

## Debug sign-in personas (REQ-072, owner "Debug button: more accounts", built 2026-12-05, uncommitted)
- `DEV_ACCOUNTS` in local.properties (gitignored): "label|email|password" entries separated by ";". app/build.gradle.kts passes it to the debug BuildConfig (escaped for the Java string); release is always "".
- `parseDevAccounts` (LoginScreen.kt) skips an entry missing a part or whose address has no "@"; the password is everything after the second "|". `DevAccount.toString()` leaves the password out.
- The login screen's Debug chip lists the personas first, by label, each signing in through `onEmailLogin`; then the existing entries unchanged (Counsel · With Cases, Counsel · Empty, Desk Message Samples, Reset Lex Hint). Test Contact (DEV_LOGIN_*) stays unless a persona has its address. Release builds show no chip.
- With client and counsel personas both present (`devAccountGroups`: a label containing "(Counsel" is counsel), the menu shows two small headers, Clients then Counsel; with one kind, no header. Labels may hold commas and brackets. The "Counsel · Empty" item hides when DEV_ADV_EMPTY_EMAIL is blank (2026-12-05: blank; "Counsel · With Cases" is C5).
- Test: `DevAccountsTest`.

## Walkthrough and hints (REQ-089, built 2026-12-10, uncommitted)
- Package `com.legumlex.client.tour`: `TourLogic.kt` (pure: step lists, flags, start and sequencing rules, `cardPlacement`, `spotlightRect`) and `TourUi.kt` (`Modifier.tourTarget(key)`, `TourHost`, `HintCard`, `TakeATourRow`). The host sits over the shell in `MainActivity` (`AppShell`); targets are the bottom-bar icons, the Consult and Cause List buttons and the header bell.
- Tours: Client Portal 6 steps, Counsel 5, Lead 4 (a step whose target is not on screen is left out). Words are string resources `tour_*`. Information only, no advice.
- Flags in SharedPreferences `tour`: `seen_{mode}_{account}_v{TOUR_VERSION}` (account = `TokenStore.accountKey()`, role and contact), `hint_{key}_{account}_v{TOUR_VERSION}`. Raise `TOUR_VERSION` to show every tour and hint again. Skip and Done both set the flag; Take A Tour (Profile, Lead More) replays without touching it.
- The tour starts 0.7 s after the person lands on their mode's home; if no target registers after a second try it counts as seen, so the REQ-087 notification prompt is never held back (`permissionMayAsk`).
- Hints (keys `consultations`, `notices`, `matters`, `calendar`, `credits`) are a shell overlay above the bar (`hintKeyFor`); never while a tour is open or due.
- Tests: `TourLogicTest`. Not verified on a device: the Lead tour (the debug picker has no lead persona).

- **REQ-096 check wording (2026-12-10):** the app no longer says "checked every morning". The Watch Daily row line and the case page row "Daily eCourts Check" show the server's `check_text` (e.g. "Next Check After 14 Dec", "Check Paused"); null or absent (older server) shows nothing. `check_paused` is parsed (`BoardCase.checkPaused`) but adds no UI: Update From Court resumes a paused check on the server. The Add By CNR line no longer quotes a daily cost. The low-credit banner still uses the server's `days_left`; the app computes no runway. [CODE K/feature/board/BoardModels.kt, BoardCasesScreen.kt, BoardWizards.kt]
- **REQ-096 A3 (2026-12-10):** the check is called Court Check. Watch Case (switch, was Watch Daily), Watched, case row "Court Check", short banner "Court Check read only X of your Y cases", Court Check wording in the CNR wizard, first steps and symbol legend. Keys and fields (`morning_check`, `per_morning`) unchanged.
- Counsel onboarding, enrolment number in blocks (REQ-117, 2026-12-18; `EnrolmentBlocks.kt`, used by `CounselWizard` and `AddCounsel`; built, unit-tested, not device-tested): the Details step has three inner steps as the web: Enrolment Number (Prefix P / PH / Other, Number, optional Suffix, Year; Other asks the prefix and the council; "Saved as PH/4/2021 (Bar Council of Punjab & Haryana)"; `enrolKey` is guidance only, the server decides P to 2018 and PH from 2019), Is This You? (`POST lead/counsel/roll` or `workspace/roll`: Yes, This Is Me fills name, state and district, Not Me types them), Where You Practise (prefilled, editable). Not on roll marks `roll_choice=not_on_roll`; claimed shows "Already Claimed: Add Certificate To Claim" (never the holder); a 429 or offline shows "Try Again Later" and lets the person type. A number read from the certificate stays locked and skips the first two. Saves send `enrol_prefix/number/suffix/year`, `enrollment_number` (standard form), `state_bar_council` and `roll_choice`. A roll match never verifies. Old 0.9.x paths are unchanged (the server still accepts `enrollment_number` alone). Tests `EnrolmentBlocksTest`.

## Counsel plan with Google Play Billing (REQ-118 phase 3, built 2026-12-18, uncommitted)
- Built: Plan screen `feature/board/BoardPlanScreen.kt` (route `board/plan`, from See Plans on Credits), mirroring the web Plan page: Your Plan (state badge, trial/renewal lines, cases on Court Check, above-cap line), Plan and Small cards with Play's formatted price, Subscribe / Start Free Trial, Manage Or Cancel In Google Play (subscription centre deep link), Extras and Cancelling cards. Hidden while `credit_view.plan` is null.
- Billing: `feature/board/PlanBilling.kt`. `com.android.billingclient:billing:9.2.1` (the Java artifact; billing-ktx 8.1+ needs kotlin-stdlib 2.2+, which the project's Kotlin 2.0.21 cannot read). Product `counsel_plan`; base plan from `plan.play.base_plan_ids[code]`; offer `play.offer_id` only while `trial_available`; `setObfuscatedAccountId(play.obfuscated_account_id)`. Purchased, unacknowledged tokens go to POST `board/plan/play`; the server acknowledges, the app never does. Restore on sign-in/app start (`PlanRestore` from MainActivity) via queryPurchasesAsync with `base_plan_id` blank (a Purchase carries no base plan).
- Server fields read beyond the first contract (accepted by the Advisor 2026-12-18, web adding): `plan.catalog[]`, `base_plan_ids` map, `plan.live_cases`, `plan.subscribe_refusal` (verify_required / pending_approval show AwaitingApproval in place of Subscribe; other codes the server message), POST `board/plan/cancel` for trial/admin/razorpay plans with the web confirm (409 cancel_in_play opens the Play subscription centre).
- Tests: `PlanBillingTest` (parsing, badges, offer choice, purchase → verify with fakes). Not exercised: a real Play purchase (no merchant account / products yet).

## Counsel case page redesign (owner, 2026-12-20, built 2026-12-20, uncommitted)
- **Source:** the owner reworked the page in the HTML mock-up (`docs/mockups/current`, "Diary: Case Page"), then asked for it in the app ("What are you waiting for?"). The brief is `docs/mockups/REQ-draft-case-page.md`; it has no REQ number yet.
- **Head:** `feature/board/BoardCaseCard.kt` `CaseCard`, a dark card (`#121211`, radius 24, faint line pattern).
  - It shows the case number with the ⋮ menu (same items as before), the parties at Inter 600 (28sp over 2 lines down to 16sp over 3, `PARTY_STEPS`), and the CNR in parts (`cnrGrouped`, 4-2-6-4).
  - Court, folder and tags, the filing line, the status edge and the Watch row left the head. They stay in Details.
- **Watch switch:** it sits in a cutout at the card's top right (`CaseNotchShape`; the cutout's width follows the switch).
  - Off: a light track, white knob left, "Watch". On: a gold track, dark knob right, "Watching".
  - It is role Switch and sends `morning_check` through `caseEdit` as before. The switch shows the new state at once, and the server's reply settles it.
- **Next case:** a gold panel at the card's right edge (`NEXT_CASE`) opens the next case in the diary's own order: `BoardRepository.nextInDiary`, `CASES_START` (Ongoing), or every case for a disposed one, page by page.
  - This holds whichever screen opened the case. Search and filters do not change it.
  - The panel is grey on the last case. When the list can be read neither from the server nor from the copy on the device it says Try Again, and a tap reads it again (`NextCase`, REQ-137). The new case replaces this one on the back stack (`NavGraph` `onNextCase`).
- **Quick actions:** `CaseQuickActions` shows Update From Court (only with a CNR and outside approval review), Share Summary, File This Case and Details, as filled ink symbols with tooltips. The Hearings header is now the word alone.
- **Needs Your Eye:** `EyeBlock`, a soft red block showing eCourts vs. Your Diary (struck through). Its button opens the same `DateAnswerDialog` (EcourtsRight). "The dates differ" and "Accept eCourts Date" are wording the owner has not yet approved.
- **Hearings:** `TimelineRowView` is laid out in three columns:
  - The date, centred, always with its year.
  - The content: the eyebrow with the eCourts mark as an icon alone (Checked one tick, Confirmed Today `DoneAll`), the title, `business`, and the countdown.
  - The orders, in their own 84dp column behind a hairline, with a faint dash when there are none.
  - Heard rows lost the "NEXT …" meta, and the upcoming dot is gone.
- **Waiting on the server:**
  - `listings[].business` is still null, so the line shows only when it is filled.
  - Party arrays for the "and Anr." / "and Ors." rule are not sent yet, so names show as sent.
- **Tests:** `CaseCardTest` (CNR parts, next-case pick, party steps, business line). `CaseHeadTest` and `CourtOrdersTest` were updated to the new head and rows. Device check: emulator only.

## Home, Calendar and court-waiting changes from the mock-up (owner, 2026-12-20, built 2026-12-20, uncommitted)
- **Source:** the owner's mock-up rounds 2 and 3 (`docs/mockups/current`, `c2.js`/`c3.js`). Picked by the owner on 2026-12-20: the Home profile card, the Calendar week swipe and the eCourts waiting messages. Alerts, Plan, the Diary list and the wizards in the mock-up already matched the app.
- **Home profile card** (`CounselHome.kt`):
  - One tick a year at the Bar (`yearTicks`, at most 30, the last one gold; none when the years are not known, REQ-137). The ticks rise in 22 ms apart.
  - The years show as a gold badge, "14 Years At The Bar" (`YearsBadge`). The number counts up when the card shows and each time the details open.
  - The details are plain lines with a quiet capitals label over each value and no icons (`DetailLine`). The lines are Chambers, Email, Mobile and District (`districtLine`: the counsel's own district, else those of their cases; court rooms are left out when the answer is read). Nothing is edited here since REQ-140 (2026-12-25): the website's profile page does that, and `ChambersWizard` is gone.
  - The details toggle (owner, 2026-12-20, "the toggle animation needs fixing") follows the mock-up:
    - The details grow open over 550 ms and fold away over 420 ms. The rule draws from the left, and the lines rise in 70 ms apart.
    - The arrow turns over 550 ms with a small overshoot. It dips while pressed, and a faint ring spreads from it on each tap.
    - The card starts closed (REQ-140); `details_open` keeps the counsel's last choice.
    - Until the first tap the arrow nods; `details_used` in the details prefs stops this.
    - Reduced motion makes all of this still.
    - The panel has 36 dp of room under the last line, and the arrow's bump is 120 x 26 dp (it was 20 dp, and 84 x 14 dp). The owner asked for this on 2026-12-20: "the bottom border needs more padding".
- **Calendar and Cause List** (`CounselCalendar.kt`):
  - `WeekRow` follows the finger, with the weeks either side in view. On release it turns the week when the drag passes 22% of the width or is a flick over 450 dp/s (`weekTurns`); otherwise it springs back. A swipe that ends while the week is turning is dropped (`WeekTurner`, REQ-137).
  - `MonthsRow` slides the month names as the month changes. Tapping a neighbouring month goes to its 1st (`monthJump`); tapping the bold month still opens the picker.
  - The day's content on the black sheet, and the Cause List's pages, slide in from the side the day moved to (`Modifier.daySlide`).
  - Reduced motion makes all of this still.
- **Waiting on the court** (`CourtWait.kt`): this covers the Add By Case Number search, its CNR fetch, and Add By CNR.
  - After 8 s a note says "The Court's Site Is Slow Just Now". After 20 s it says "Still Waiting On The Court" and offers Stop Waiting, which cancels the call.
  - A failure the court or the network caused gets its own screen with Try Again and Back. `courtFail` decides which: No Connection (with "Nothing Charged"; only when the request surely never left the phone, `neverSent`, REQ-137), Your Connection Dropped (it may have been sent; no chip), No Answer Yet (a socket timeout), The Court's Site Is Down (5xx with `ecourts_failed`: nothing charged), Something Went Wrong (any other 5xx: our own server) or You Stopped Waiting.
  - The balance is read again after any of these. Refusals the server words itself (402, a wrong number, an expired lookup) keep their old handling.
  - The wording is REQ-137 Part D, second round (owner, 25 Dec 2026: "Do not keep the wording long"): at most three short sentences: what, what to do, charged or not. "You won't be charged twice" rests on the server's REQ-137 Part B. Order fetch and Import do not use it yet.
- **Tests:** `MockupRoundTest`. Phone check: still to do; the AIN065 was locked when the build was installed.

## Case page: no three-dot menu (owner, 2026-12-20, built, uncommitted)
- The owner said: "It looks repetitive. Do we really need this hamburger three-dot button?" Later: "Add those buttons that are needed next to the buttons below the card."
- The card has no menu beside the case number now. The menu's three actions that were nowhere else join the row of symbols under the card, so the order is: Update, Share, File, Details, All Kept Orders As One PDF (only when `combinedOffered`), What The Symbols Mean (?), and Remove From Your Diary (bin, still behind its confirmation).
- The row shares out its width, at most 56 dp a button, so seven fit on a phone.
- **The Legum Lex mark on orders.** The server's counsel order fetch (`Board_ecourts::order_fetch`) saves the court's copy without the mark that the staff sweep adds (`Order_watermark`). The app shows what the server serves, so the fix is on the server: see `docs/mockups/REQ-draft-order-watermark.md`, which is for the Advisor.
  - **Built on the server as REQ-122.** The Advisor committed it on dev (board `4c4ac05`, cases `fde0b3cf`) after the test engineer's check, with all 9 suites passing. New counsel fetches carry "Legum Lex · <site>" up the left margin and "Retrieved from the court's record by Legum Lex on <date> · CNR … · <file>" at the foot. Copies kept before it stay unmarked. There is no app change.
  - It reaches production only once the owner approves the push and pulls it. Not yet seen in the app: that needs a paid order fetch, and the Advisor's sample was a near-blank page.

## Counsel case page: the hearings list (REQ-163 B, 2026-12-30)

- `BoardHearings.kt` replaces `CaseRecordSection`/`TimelineRowView` (district) and `HighCourtSection` (facts, Listings, Orders, server cards); earlier sections of this page describing those are superseded. The black case card is unchanged.
- `hearingRows` joins High Court listings, hearing records and orders by date, newest first, dateless orders last. Status: Heard, Listed (High Court, nothing says heard), Not Listed (dropped), the next date's days to go, No New Date Yet. A held case shows no rows; a names-hidden one no orders; a court-hidden order has no icon.
- `fetchAsk`: a fetch that costs credits asks once. With no `price` from the server (plans off) the order's `cost`, else `credits.costs.order`, is asked, district and High Court alike. The case page is the only place that fetches an order.
- Details (`detailRows`): case facts only; a High Court case uses the server's `high_court.facts`. No Filed row: the server sends no filing date. Date History, check, price and source rows are gone. High Court connected cases, advocates and objections are no longer shown in the app.
- Tests: `HearingsTest`.
- Names in proper case (2026-12-30): `data/PartyName.kt`, a port of the server's `board_party_name` (change both together), applied where cases are parsed (board, High Court facts, matches, client cases and hearings). Display only; `share_text` and alert wording stay the server's. Tests: `PartyNameTest`.
- Cases list (REQ-164, 2026-12-30): one tap on a row opens the case; the unfolding part, `openNextLine`, `noNextDate` and `CasesListModel.open` are gone (earlier sections describing them are superseded). The card is unchanged.

## Counsel case page: hearing cards, case card, connected cases (REQ-164, 2026-12-30)

Supersedes the year labels and order numbers of REQ-163 B and the Watch switch of 20 Dec.
- Hearing card (`BoardHearings.kt`): 66dp, 18dp apart, plain thread; 4dp edge (`HearingRow.edge`: green heard, red not listed, urgent or passed, ink next, grey otherwise); day, month, year; detail = High Court list, or "Next for X" only when it differs from the purpose. `HearingRow.badge` names the judge on the first card of each run (compared without case, spaces, titles): server `listings[].judge_shown` / `high_court.listings[].bench_shown`, else (field absent; blank means none) the judge or bench in proper case ("Ld. " for a district one without a title).
- Case card (`BoardCaseCard.kt`): cutout holds Update From Court (district only, `canReadNow`), Details, Watch (signal icon, `Role.Switch`, toast). A stopped High Court check shows it greyed and off.
- Connected cases (`BoardConnected.kt`): `high_court.connected` [type, number, year, cnr, last_order_on, case_id, application (optional, else type starting CM)]; none for held or names-hidden. Arrow opens the counsel's case; plus opens Add By Case Number (High Court) with the number filled in, price before the find. Tests: `HearingsTest`, `CaseHeadTest`.
- Court text (purpose, next purpose, High Court list + " List", stage, category) is shown through `partyName()`, the same rule as the server's. REQ-165: the workspace names "the court", never eCourts or a website; CNR, myCases.txt and add-by-hand instructions keep the name.
- New Order alerts (REQ-178, 2027-01-01): `order_id` opens the case at that order (`?order=` on the case route), marked, with its price. A counsel push waits for the sign-in or its own account, and marks itself read by `PUSH_ALERT_ROW`. `held` orders ask "Open This Order?". Tests: `AlertOrderTest`.

## Team, counsel (REQ-177, 0.9.8)
feature/team/counsel: Team tab (only while board/summary has `team.on`, in place of Upgrade), person pages, CV viewer, Hide From Juniors And Clerks on the case page. API and models in data/team. Photos in memory, CV in cache/board.
