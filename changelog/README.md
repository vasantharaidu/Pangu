# Pangu (பங்கு) — Full Version History Archive

From the initial Pangu expense-splitting foundation to the latest release. Inside the app, **What's New** displays only the latest **4 releases** to keep the screen clean and easy to scan — this folder archives the full journey.

---

## v1.0.63 — Silent Background Updates & Stale-APK Cleanup
- **Silent Android Background Download (`PanguUpdateDownloader.kt`, `UpdateCheckWorker.kt`, `PanguGitHubUpdateController.kt`)**: Automatically detects newer signed GitHub Releases, silently downloads `Pangu.apk` into app cache with zero extra permissions and zero `DownloadManager` notification noise, validates package name and version via `PackageManager.getPackageArchiveInfo`, and surfaces a 1-tap **Install** prompt (Android OS requires user approval to install sideloaded APKs).
- **Automatic Stale-APK Cleanup**: Clears cached APKs and pending update prompts automatically on resume and background check whenever the installed version is already equal to or newer than the cached file (for example, after a manual upgrade).
- **Silent Web PWA Refresh (`public/js/app.js`, `public/sw.js`)**: Refreshes caches and updates the service worker silently when a newer `version.json` is published, auto-reloading once when no modal or input field is active so edits are never lost.
- **2-Column Exact & Percent Split Table with Auto-Residual (Android & Web PWA)**: Replaced tall stacked share inputs with compact `Member | Amount (₹)` rows with checkboxes and right-aligned tabular inputs. In Exact mode, the remaining amount automatically fills into the last selected member (marked `Auto`), and when Total is blank a 1-tap `Use ₹…` button sets the total from the entered shares.

## v1.0.62 — Quick Navigation, Bottom Audit Bar & Smart Add Expense
- **Back & Home Navigation (Web PWA & Android)**: Added a compact `Back` · breadcrumb · `Home` quick navigation bar across secondary tabs, Profile sub-pages, Diagnostics, and Group Details, with browser history/`popstate` support on Web and hardware `BackHandler` support on Android (duplicate back buttons removed).
- **Pinned Activity Audit Access (Android)**: Added a compact bottom **Activity Audit** bar with live entry count inside Group Details plus extra bottom scroll padding on both Audit Activity lists so no cards sit hidden behind navigation chrome.
- **Simplified Add Expense & Smart Categories (Android & Web PWA)**: Streamlined the Add Expense sheet with side-by-side Amount & Date, single scrollable Category and Paid By rows, collapsible Split & Notes sections, conditional closed-month notices, and offline **Smart Category** auto-detection (learned group history + keyword matching) aligned with UPI QR scans.

## v1.0.61 — Group Creator & App Admin Expense Change Review
- **Creator & App Admin Approval (Firestore Rules, Android & Web PWA)**: Group creators (`createdBy`) and the verified app admin (`vasantharaidu@gmail.com`) can now confirm, reject, or cancel their own pending expense change requests while keeping the full pending diff and audit trail intact.
- **Strict Peer Guard Preserved for Members**: Regular members still cannot approve or reject their own edits or deletions — another active member (original payer, group creator/admin, or peer) must review them.
- **Accurate Eligible-Approver Labels**: Pending confirmation cards and edit/delete notices dynamically exclude the requester when listing eligible reviewers so the UI clearly matches enforcement rules.

## v1.0.60 — Peer Confirmation for Expense Edits & Deletions
- **Option A Peer Confirmation Gate (Firestore Rules, Android & Web PWA)**: In any multi-member group, **every** edit or deletion of an existing expense now creates a pending change request (`expense_change_requests`) without changing expenses, balances, or ledger adjustments until confirmed.
- **Eligible Peer Reviewers**: Confirmation or rejection (with optional note) can be performed by the original payer, the group admin, or any other active linked member apart from the requester (`approverUid != requestedByUid`). Requesters can also cancel their own pending requests, while solo 1-member groups continue editing immediately.
- **Full Audit & Notification Parity**: Added `EXPENSE_CHANGE_{REQUESTED,APPROVED,REJECTED,CANCELLED}` audit entries, Android notifications, pending change diff cards in Group Overview, and locked Edit/Delete buttons with pending status badges while a request is open.

## v1.0.59 — Install & Upgrade Welcome Showcase Video
- **New Pangu Welcome Video (`pangu_opening_video.mp4`)**: Replaced the opening showcase video with the new Tamil voiceover Pangu reel, stripped the Gemini sparkle watermark (`delogo`), synced exact `0.000s–10.000s` clocks with zero B-frames and a smooth `9.60s–10.00s` audio fade-out, compressed from **5.7 MB → 2.1 MB**, and updated the matching `44 KB` end-card poster.
- **First-Install & Upgrade-Only Gate (Android & Web PWA)**: Instead of playing on every cold launch, the opening video now plays automatically **only on first install or when upgrading to a newer app version** (`last_seen_splash_version_code < BuildConfig.VERSION_CODE` via `SharedPreferences` on Android; `localStorage.pangu_splash_version !== PANGU_WEB_VERSION` on Web PWA, SW cache `pangu-pwa-v1.0.59-r1`). Deep links bypass cleanly and manual replay remains available in **Profile → Theme Packs**.

## v1.0.58 — Video, Audio & Download Sync + Polite Audio Focus
- **Live Video, Audio & Download Time Sync (`TeaKadaiVideoBanner.kt` & Web PWA)**: During active APK downloads, the Chai Kadai video now stays aligned with real download progress (`0% → 100%`) using gentle clamped playback speed (`0.75×–1.45×`), smart burst re-syncing, clean stall pausing, a live **`Sync • X% · ts / dur`** timestamp badge, and a **Replay** button once download hits `100%`.
- **Update Video Timing & Ending Polish**: Re-encoded `pangu_tea_kadai_update.mp4` with zero B-frames, keyframes every 0.5s, and exact `0.000s–11.000s` clocks; re-timed **"Master oru boost without sugar"** and **"Master oru coffee half sugar"** to match spoken audio; removed the ending rounded-border pop-in with a smooth push-in; added a 1s joyful resting hold and smooth quarter-sine audio fade-out.
- **Opening Video Optimization & Polite Audio Focus**: Re-encoded `pangu_opening_video.mp4` (`1.6 MB → 1.4 MB`) with zero B-frames, keyframes every 1s, and exact `0.000s–10.000s` clocks, plus added `VideoAudioFocusHelper` so Pangu's video players politely duck/pause background music and release focus cleanly on pause, mute, completion, or exit.
- **MediaPlayer Reliability & Web Cache Refresh**: Avoids calling `playbackParams` before `start()`, throttles scrub seeks, restarts silent autoplay from `0` when unmuting on Web, and cache-busts both MP4s (`pangu-pwa-v1.0.58-r1`).

## v1.0.57 — Perpetual Global Festivals & Calendar Date Pickers
- **64 Indian & International Festivals (Perpetual Engine)**: Automatically computes all major Indian (national, regional, solar, lunisolar) and International festivals (fixed, nth-weekday, Christian Computus, Islamic Hijri, East Asian lunar) for **every year forever** across all 12 Pangu currencies — zero hardcoded yearly tables and zero raster bloat.
- **Owner Admin Perpetual Festival Calendar**: Added an expandable festival calendar inside **Profile → Owner Admin → Theme & Seasonal Engine** with a year stepper and **All / Indian / International / INR / USD** filters.
- **Calendar Date Pickers for Manual Dates**: Replaced raw month/day number fields with native **calendar date pickers** for editing core seasonal theme windows and added **Add Manual Festival** (custom name, greeting, start/end calendar dates, optional **Repeat every year**, and currency scope with strict currency isolation).
- **Fixed PWA Add / Edit Expense Modal**: Fixed a startup `ReferenceError` on `upiBannerPayLink` in `public/js/modals.js` that prevented the Add/Correct Expense modal from opening in the Web PWA.

## v1.0.56 — Clean Opening Video, Progress-Synced Update Video & Smart Seasonal Greetings
- **Opening App Video Cleaned (Android & Web PWA)**: Removed the bottom-right Gemini sparkle watermark from `pangu_opening_video.mp4` using targeted `delogo` with full 720×1280 framing and original audio preserved.
- **Once-Only / Progress-Synced Update Video**: Disabled infinite looping on the Chai Kadai update video so it plays once (with a **Replay** button) when idle. On Android, during active update downloads/installs, it scrubs dynamically from **0% → 100%** to match real progress with a live percentage badge (Web also supports once-only playback, Replay, and progress seek hook).
- **Smart Seasonal Greetings**: Tightened Christmas to **Dec 1–26**, moved New Year to **Dec 27–Jan 5** so expired greetings hand off cleanly to the next celebration, and hid Home/Group greeting banners when no festival is active instead of showing a fallback `"Heroic Mode"` greeting.

## v1.0.55 — Member-Only Push Security & Sign-Out Token Cleanup
- **Sign-Out & Account Deletion Token Hygiene (Android)**: Pangu now deletes this device's FCM token from `users/{uid}/fcm_tokens` and clears local sync state before signing out or deleting an account so shared devices never receive alerts for previous accounts.
- **Hardened Free-Forever Push Sender (`supabase/functions/notify-group-message`)**: Enforces strict active, non-archived group membership, rejects anonymous sessions, locks CORS to `https://ourpangu.web.app`, returns HTTP `401` on invalid/expired tokens, and automatically deletes stale/unregistered FCM tokens.
- **Server-Only Dispatch Ledger (`firestore.rules`)**: Explicitly locks `groups/{groupId}/reminderDispatches/{dispatchId}` (`allow read, write: if false`) so clients can never read, forge, or replay notification dispatches.

## v1.0.54 — Tanglish Group SMS Composer & Updater Fallback
- **Editable Group SMS Composer (Android & Web PWA)**: Tapping **Group SMS** now opens an editable composer with three quick templates (**Summary**, **Reminder**, **Quick Note**), a friendly Tanglish greeting, **Total Spend** (when greater than zero), and quick **Share / Copy** options.
- **Resilient In-App Updater**: Both the foreground GitHub updater and background update checker now fall back to scanning recent stable releases for the newest valid `Pangu.apk` if `/releases/latest` is ever missing it.

## v1.0.53 — Create Group from Phone Numbers, 1-Tap Group SMS & Release Guard
- **Create Group from Phone Numbers (Android & Web PWA)**: Bulk-paste comma-, semicolon-, or newline-separated numbers (with optional names like `Arun - +91 91234 56789`) to add up to 49 members at once with automatic deduplication. Email is now optional during group creation so phone-only members can link their Google login later via invite link.
- **1-Tap Group SMS**: Added a **Group SMS** button inside every group's **Members** tab that opens the default Messages app pre-filled with all member phone numbers (`smsto:`/`sms:`) and a cycle balance summary — zero SMS or Contacts permissions required, with share-sheet/clipboard fallback.
- **Legacy Release Guard**: Disabled the re-created `android-release.yml` ("Studio Mobile") push trigger so GitHub Releases always come from `release-apk.yml` (`Pangu.apk`).

## v1.0.52 — Opening Video with Audio, New Chai Kadai Update Video & Release Fix
- **Opening App Video with Audio (Android & Web PWA)**: Added the full-screen Pangu opening video (`pangu_opening_video.mp4`, H.264 + AAC) with audio on launch, mute toggle, Skip button, live progress bar, Replay/Pause preview controls, and automatic fallback to the 6-scene animated splash.
- **Chai Kadai Update Screen Video (v3)**: Replaced the update banner video with the cropped `670×430` Chai Kadai reel (`734 KB`) featuring drink close-ups, 6 friends, and the `"Bhai token vanguga token"` punchline, complete with mute/unmute toggle and 5-tap speed-up Easter egg.
- **GitHub Release Fix**: Removed the stray `.github/workflows/android-release.yml` workflow that published `StudioMobile` APKs and added `make_latest: "true"` to `release-apk.yml` so the download link always points to `Pangu.apk`.

## v1.0.51 — Pull-to-Refresh, iOS & Web Share Link & Chai Kadai Update Video
- **Pull-to-Refresh (Android & Web PWA)**: Pull down and release on any main tab (**Home**, **Groups**, **Activity**, **Profile**) or group tab (**Overview**, **Activity**, **Member**, **Chat**, **Chart**) to force-sync fresh data from Cloud Firestore servers.
- **Share Download Link with iOS & Web URL**: Updated **Share Download Link** on both Android and Web to include `https://ourpangu.web.app` (iOS & Web) alongside the Android GitHub Releases link, showing both URLs inside the share sheet card.
- **Chai Kadai Update Screen Video**: Added the cropped 3:2 Chai Kadai animated video (674 KB, with audio, poster image, mute/unmute toggle & 5-tap speed-up Easter egg) to the **System Upgrade** screen on Android and **App Version & Install** on Web.

## v1.0.50 — Member Photos, Interactive Image Cropper & Share App Bottom Sheet
- **Member Photos Visible in Groups (Android & Web PWA)**: Added `photoDataUrl` to group member records with automatic sync from your profile DP (including one-time sync on opening a group). Member avatars now appear in the **Member** tab, **Simplified Settlements**, and **Chat**.
- **Interactive Image Cropper (Zero Dependencies)**: Added pinch/drag/slider zoom, 90° rotation, and reset crop dialogs before saving **Profile** (circular) or **Group** (rounded-square) photos, keeping compressed JPEG data URLs lightweight inside Firestore.
- **Share App (APK or Link) Bottom Sheet**: Replaced inline share controls with a clean **`Share App (APK or Link)`** button in **Settings** and **App Updates**, opening a two-option bottom sheet for direct **Share APK File** (with live installed APK size) and **Share Download Link** (`https://github.com/vasantharaidu/Pangu/releases/latest`).

## v1.0.49 — Startup Splash, Changelog Video with BGM, Notifications, APK Share & Web Fix
- **6-Scene Startup Splash Animation (Android & Web PWA)**: Zero-dependency warm frosted Liquid Glass intro covering Tea Kadai, Jokes & Banter, Kolli Hills Road Trip, Split Expenses (`₹6,060` → `3 × ₹2,020`), Instant `upi://pay` Settlement countdown, and Pangu (பங்கு) Logo Reveal. Includes top-right **Skip**, slim 6-segment progress bar, deep-link bypass, and **Replay Startup Animation** with preview controls inside **Profile → Theme Packs**.
- **Release Changelog Video with Ambient BGM**: Interactive animated version-to-version reel (`v1.0.44 → v1.0.49`) with synthesized ambient BGM (`AudioTrack` on Android, Web Audio API on Web) inside **What's New** — zero extra dependencies or large media files.
- **Android Chat & Expense Notifications**: Dedicated notification channels for **Group Chat Messages** (high priority) and **Expense Added & Removed**, with deduplication, group deep-links, and matching Firebase Cloud Functions (`notifyGroupMembers`, `notifyGroupExpenses`).
- **Direct APK File Sharing**: Replaced link sharing in **Profile → Settings → Share Pangu App** with direct `FileProvider` APK sharing (`Share APK` & `WhatsApp`).
- **Re-importable Backup CSV, Group Email Wrap PNG, Plain Name & Web Fix**: Added re-importable backup CSV export, clearer Group Email reports with Monthly Wrap PNG image attachment & WhatsApp share, simplified launcher name to plain `Pangu`, and fixed the `ReferenceError` preventing groups from opening on the webpage.

## v1.0.48 — Owner Reset, Full Cycle Revert, Transaction Popups & Character Voices
- **Owner Group Reset & Archive Controls**: Group owners can either archive an old group & start a fresh ₹0.00 copy (keeping members & currency) or double-confirm resetting the current group back to ₹0.00 (`resetCount` tracked in ledger).
- **Unblocked Revert Close Month**: Allowed reverting the most recently closed cycle even when the active month already has expenses, settlements, or adjustments (migrating entries back and folding same-cycle reversals). Supports direct Owner revert, active member confirmation, and one-tap owner/member email notices.
- **Monthly Wrap & Carry-Forward Reconciliation**: Captured close-cycle reversals, carry-forward opening balances, confirmed settlements, and stored-summary mismatch warnings in Monthly Wrap, plus one-tap **Reconcile Carry-Forward** & unblocked **Sync Stored Balances**.
- **Theme Animations, Transaction Popups & Character Voices**: Animated transaction popup cards (`Transaction Added`, `Transaction Updated`, `Transaction Removed`, `Settlement Confirmed`, `Cycle Reverted`, `Group Reset Complete`), crisp button press springs, December Christmas bells/stars/snow/Santa animations, and natural character voice lines (Jarvis, Thor, Hulk, Madras Coffee, Santa).

## v1.0.47 — Polish, Tea Kadai Upgrade, Anonymous Feedback & DP
- Replaced concentric ring upgrade visual with an animated South Indian **Tea Master pouring meter-tea & friends chatting** scene with a hidden 5-tap Easter egg.
- Fixed theme-apply override so picking a Theme Pack (e.g. Stormbreaker) turns off Match Phone Wallpaper and harmonizes all Material 3 surface/switch colors.
- Simplified **Settings**, **Theme Packs**, and **Diagnostics** (KISS): removed duplicate theme settings from Settings, tucked Sound & FX into a collapsible drawer, and kept Diagnostics focused on core health.
- Switched **Feedback** to truly **anonymous** in-app submission (no email/UID/name stored) with a warm thank-you confirmation and an optional separate email note for replies.
- Made **Sign Out** instant by signing out immediately and clearing CredentialManager in the background.
- Upgraded **Profile Picture (DP)**: defaults to the registered Google account photo / deterministic email monogram avatar, with reliable Photo Picker upload & reset.
- Trimmed in-app **What's New** to the latest 4 versions and created this `changelog/` archive.

## v1.0.46 — Cycle Close Reliability & Monthly Wrap Accuracy
- Added Early Close Notice when closing a billing cycle before the calendar month ends.
- Unblocked Revert Close Month when deleted late entries net out to zero per member.
- Scoped Monthly Wrap strictly to the selected cycle with exact percentages and regular/late/reversal breakdown.
- Added Reversed badges on closed-cycle expenses and automatic + manual Sync Stored Balances.

## v1.0.45 — Revert Close Month & Worldwide Festivals
- Two-person Revert Close Month with mandatory reason, auto-rollover pause & zero-sum verification.
- Currency-aware worldwide festivals across all 12 currencies with Christmas bells, stars, Santa sleigh & reindeer.
- Chai, Snacks & Share animated update showcase (pure vector/Canvas, APK well under 20 MB).

## v1.0.44 — Web PWA Startup Fix
- Fixed Web PWA startup SyntaxError that prevented `ourpangu.web.app` from opening.
- Network-first Service Worker & no-cache JS/CSS headers to prevent stale module mismatches.
- Non-blocking auth boot and preserved Follow Phone theme mode on reload.

## v1.0.43 — Owner Admin Overhaul & Seasonal Theme Engine
- Overhauled Owner Admin console with clean KPI grid, approval workflow, From/To Premium dates & Theme Engine.
- Automatic Premium expiry notifications (7 days, 1 day & expired) plus in-app renewal warning banner.
- Dynamic Seasonal & Heroic Theme Engine with symbol-only Doomsday, Christmas, New Year, Pongal & Diwali artwork.
- Fixed Theme Pack screen shift on selection and added live Preview-Before-Confirm dialog.

## v1.0.42 — Startup Crash Fix
- Fixed immediate startup crash from v1.0.41 caused by adaptive launcher icon rendering in splash & upgrade screens.
- Added R8 keep rules for background update checks and home screen balance widget.

## v1.0.41 — System Upgrade UI, Currencies & Widget
- Full-screen System Upgrade UI with size/date chips, 3-step tracker & auto update notifications.
- Per-group currency setup across 12 currencies (INR, USD, EUR, GBP, AED, SGD, MYR, SAR, QAR, JPY, AUD, CAD).
- Animated Monthly Wrap summary card per group cycle with category bars & one-tap share.
- Lightweight native Home Screen balance widget with quick-add shortcut.
- Adaptive phone theme sync (Follow Phone auto Light/Dark + Android 12+ Material You + Use Default).
- Animated cold-launch splash & 6 new Theme Packs (20 total).

## v1.0.40 — Size Slim-Down & Per-Group Styling
- Major APK slim-down with compressed banners and release shrinking (all features intact).
- Dark theme font & card contrast improvements across Liquid Glass, Heroic & Classic palettes.
- ON/OFF chime & voice cues when toggling Sound Effects, Voice Acknowledgements or Celebration FX.
- Profile & Group pictures via zero-permission Photo Picker.
- Per-Group theme & layout overrides + Owner Admin Console (testing mode).

## v1.0.39 — Profile Studio Hub & Multi-Language Voices
- Clean Profile menu hub separating Personal Info, Theme Packs, Settings, Update, What's New & Feedback.
- 14 one-tap Theme Packs incl. Neon Arcade, Temple Silk, Madras Coffee, Monsoon Aurora, Solar Sunset & Emerald Zen.
- Offline Retro 8-Bit & Temple Bell synth chimes + diamond & pixel celebration FX.
- 4 Voice Styles across English, Tanglish, Tamil, Hinglish & Hindi.
- Persistent auto-update banner & Delete Account confirmation flow.

## v1.0.38 — Heroic Packs & Voice Acknowledgements
- 6 Heroic palettes, 3 tactical layouts & custom 16:9 pack banners.
- Sound effects, offline voice acknowledgements & celebration overlays.
- Free vs Pro (₹99 / 3 months) roadmap card.

## v1.0.37 — Group Sync, Solo Delete & UPI QR Scan
- Fixed group listing permissions for created and joined groups.
- Solo-creator Delete Group option on Android and Web PWA.
- Scan UPI QR directly inside Add Expense (camera, gallery & paste).

## v1.0.0 – v1.0.36 — Foundation Era (Summary)
- Started Pangu (பங்கு) as a shared expense tracker in exact integer paise for groups & flatmates.
- Built Google Sign-In via Credential Manager, real-time Firestore ledger sync, equal/exact/percentage splits, UPI settlements with variance tracking, monthly billing cycle rollover, audit trails, WhatsApp reminders, CSV bulk import, and the companion Web PWA (`ourpangu.web.app`).
