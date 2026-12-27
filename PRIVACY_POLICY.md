# CONVOY — Privacy Policy

**Effective date:** 24 December 2026 · **Last updated:** 27 December 2026
**App:** CONVOY for Android (`com.example.convoy`)
**Contact:** seifa2149@gmail.com

> A publish-ready web version of this policy is in [`docs/privacy-policy.html`](docs/privacy-policy.html)
> (with data-deletion instructions in [`docs/data-deletion.html`](docs/data-deletion.html)).

**The short version.** CONVOY helps a group of drivers stay together in a convoy. We use your
location to show you and your convoy members where everyone is, and Firebase / Facebook Login only
if you use cloud sync or sign in with Facebook. We do not sell your data, we do not show ads, and we
do not post to Facebook on your behalf. You can delete your account and data in the app at any time
(Profile → Delete Account & Data), or by emailing seifa2149@gmail.com.

---

## 1. Data we collect

### 1.1 Account and profile data
- **Guest / local session.** Continuing as a guest creates a random user ID and stores your driver
  name, vehicle description and session on your device. If cloud sync is configured, the app creates
  an anonymous Firebase Authentication user.
- **Facebook Login.** If you choose *Continue with Facebook* or *Link Facebook*, we receive basic
  information from Facebook: your Facebook user ID, name, email address (if you shared it with the
  app) and profile picture URL. We never receive your Facebook password and we never post content to
  Facebook on your behalf.
- **Optional profile details** you enter: driver name / handle, vehicle description (for example
  "Red SUV") and a profile photo you pick with Android's system photo picker. Photos are downscaled
  to a small JPEG (about 256 px) before storage.

### 1.2 Location data
- **Precise location** (GPS and network) is used only when you grant location permission and location
  tracking is active for a convoy. It powers the live convoy map, separation/distance warnings,
  routing and nearby place searches you request. Tracking can run in a foreground service with an
  ongoing notification while a convoy is active, and may continue briefly while the app is in the
  background or the screen is off if you grant background location permission.
- **Shared with your convoy.** While you are a member of a convoy, your latest position (latitude,
  longitude, heading, speed, accuracy, update time) and online status are stored with the convoy in
  Firebase Realtime Database and visible to the other members of that convoy. The shared position is
  overwritten on each update and is removed when you leave the convoy, when the convoy is disbanded,
  or automatically when your app disconnects.
- **No location history.** CONVOY does not keep a history of your past positions. Map tiles
  (Esri Dark Gray Canvas or OpenStreetMap tiles via osmdroid, depending on the app build) receive
  technical request data (IP address, CONVOY User-Agent), not your identity. Route requests send
  origin, stops and destination coordinates to the OSRM routing service. Nearby-services searches
  (fuel, restaurants, car services, hospitals) send the search area to the Overpass API, and
  place-name searches are sent to Android's Geocoder provider (which may contact Google or another
  location provider).

### 1.3 Convoy content
- Convoys you create or join: convoy name, invite code, members and roles, shared destination,
  timestamps and online status.
- Content you send in a convoy: text messages, road reports (type, description, coordinates),
  checkpoints, and push-to-talk / voice status and audio transmitted through live voice features.
  Voice audio is processed only while you actively use a voice feature.
- Other members of the same convoy can see your profile name, vehicle, role, online status, shared
  location and the content you send to that convoy.

### 1.4 Device, audio and diagnostic data
- **Microphone** is used only when you actively use push-to-talk / voice features and have granted
  microphone permission. CONVOY does not record audio in the background.
- **Notifications** are used for the required ongoing location-tracking notification and convoy alerts
  (if enabled).
- **Crash and diagnostic data:** Release builds configured with Firebase may use Firebase Crashlytics
  to collect crash stack traces, device model, OS version, app version and diagnostic identifiers.
  Debug builds do not send crash reports. We do not use advertising identifiers or third-party ad
  networks.
- **On-device storage:** profile and session preferences, local convoy cache (including invite codes
  you create/join), and your profile photo are stored in the app's private storage. Android cloud
  backup is disabled for the app so your session is not included in device backups.

## 2. How we use data

| Purpose | Data used |
| --- | --- |
| Create/manage guest accounts, recovery, Facebook linking and cloud sync | User ID, Facebook login data (name, email, picture, Facebook user ID), profile fields, avatar |
| Create, join and run convoys; show members, invite codes and destinations | Convoy content, profile data |
| Live positions, separation warnings, route guidance and nearby places | Location, map coordinates |
| Convoy chat, road reports, checkpoints and voice / PTT | Convoy content, microphone audio while in use |
| Reliability, security and crash fixes | Crash/diagnostic data, technical logs |
| Answer deletion and privacy requests | Account ID, membership index, convoy content |

Where applicable law (such as the GDPR) requires a legal basis, we process data to provide the
convoy features you request, based on your consent for location, microphone and notifications (which
you can withdraw in Android Settings), and for our legitimate interest in keeping the app secure and
working. We do not use your data for automated decision-making or profiling, and we do not sell it.

## 3. When we share data

- **Other members of your convoy** — as described above.
- **Google Firebase** (Authentication, Realtime Database, Crashlytics) — cloud infrastructure
  provider acting on our behalf.
- **Meta / Facebook** — only if you choose Facebook Login or link Facebook, to authenticate you and
  (when you use Facebook sign-in) recover your account on a new device.
- **Map, routing and place services** — Esri / OpenStreetMap tile servers, OSRM routing, Overpass
  API and Android's Geocoder provider receive the technical request data needed to return map tiles,
  routes, nearby places or place suggestions (IP address, User-Agent, requested coordinates or text).
- **Legal and safety** — we may disclose data if required by law or necessary to protect safety and
  rights.

We do not share personal data with advertisers or data brokers.

## 4. Storage, security and retention

- Cloud data is stored in Google Firebase and protected in transit with HTTPS/TLS where supported.
  Device backups are disabled (`allowBackup="false"`).
- Firebase Realtime Database security rules restrict convoy data to members of that convoy and
  restrict your profile and personal membership index to your own account.
- Location records are overwritten with the latest position and removed on leave/disconnect.
  Messages, road reports and checkpoints stay in a convoy until removed or the convoy is disbanded.
  Crash reports follow Firebase Crashlytics retention settings.
- In local mode (no cloud configured) all data stays on your device and is removed by uninstalling
  the app or clearing its storage.
- No method of transmission or storage is completely secure; we work to protect your data but cannot
  guarantee absolute security.

## 5. Your choices and deleting your data

- **Permissions:** you can deny or revoke location, microphone and notification permissions in
  Android Settings at any time; some features will be limited without them.
- **Sign out:** clears your session on the device and signs out of Firebase Auth.
- **Delete Account & Data (in the app):** open Profile → Delete Account & Data. In cloud mode, the
  app first deletes your Realtime Database data — your messages, road reports, checkpoints and
  push-to-talk status in each convoy, your membership (if you are the leader, leadership is
  transferred to another member; if you are the last member, the convoy, its invite code and its data
  are deleted), your `users/{uid}` profile and photo, and your membership index — and then deletes
  your Firebase Authentication user. Local session, photo and convoy storage are wiped. For
  Facebook-linked accounts, Firebase requires a recent login, so the app asks you to confirm with
  Facebook first; cancelling leaves your account and data untouched.
- **By email:** write to seifa2149@gmail.com from the email associated with your account (or tell us
  your Facebook name and app user ID). We will delete your account and data within 30 days and may
  ask for reasonable verification.
- **Facebook data deletion:** step-by-step instructions are on the
  [`docs/data-deletion.html`](docs/data-deletion.html) page (use its public URL for Facebook's "User
  Data Deletion" setting). You can also remove CONVOY from Facebook → Settings & Privacy → Settings →
  Apps and Websites at any time.
- **Other rights:** depending on your location (for example EEA/UK/California), you may have the right
  to access, correct, export, delete, restrict or object to processing of your personal data, and to
  complain to your local data protection authority. Contact us to exercise these rights.

## 6. Children

CONVOY is not directed to children under 13 (or the minimum age required in your country), and we do
not knowingly collect personal data from children. If you believe a child has used the app, contact
us and we will delete the account and its data.

## 7. International transfers and changes

Firebase, Meta and the other providers named above may process data in countries other than yours
under their own safeguards and terms. If we add features that change how data is handled, we will
update this policy and the effective date above; material changes will be reflected in the app or
its release notes. Where required, we will ask for your consent before applying a material change to
data already collected.

## 8. Contact

CONVOY app team — **seifa2149@gmail.com**
