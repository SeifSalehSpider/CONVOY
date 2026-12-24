# CONVOY — Privacy Policy

**Effective date:** 24 December 2026
**App:** CONVOY (Android application, package `com.example.convoy`)

CONVOY is a convoy coordination app. It helps a group of drivers stay together: members create
or join a convoy with a 6-character invite code, see each other on a map, share a destination,
chat, send road reports and checkpoints, and receive separation and voice (PTT) updates.

This policy explains what data CONVOY processes, why, where it is stored, and the choices you
have. **In local mode (when the app is built/run without a Firebase project) no data leaves your
device.** In cloud mode the app uses Google Firebase and optionally Facebook Login as described
below.

---

## 1. Data we collect

### 1.1 Account and profile data
- **Sign-in identifier.** In cloud mode, an anonymous Firebase Authentication user ID is created
  for a guest session. If you choose to link or sign in with Facebook, we receive your Facebook
  user ID, name, email address (if shared by Facebook) and profile picture URL from Facebook, and
  Firebase links them to the same account ID.
- **Profile details you enter:** driver name/handle, vehicle description (e.g. "Red SUV"), and an
  optional profile photo that you pick from your device's photo picker. Photos are downscaled to a
  small 256 px JPEG before storage.

### 1.2 Location data
- **Precise location** (GPS/network), only when you grant location permission and while location
  tracking is active for a convoy. Location is used to show your position on the convoy map, to
  share it with members of your active convoy, to compute separation warnings, distances and
  routing, and to show nearby points of interest you request.
- In cloud mode, your current position (latitude, longitude, heading, speed, accuracy and the
  time it was updated) is written to your membership record of the active convoy in Firebase
  Realtime Database, where the convoy's members can read it. Location updates are removed when you
  leave the convoy or disconnect; if the app is killed, Firebase `onDisconnect` removes the shared
  location. Location history is **not** kept by CONVOY.
- Requesting nearby gas stations sends the map coordinates you are viewing to the Overpass API.
  Requesting a route sends your origin/destination coordinates to the OSRM public routing server.

### 1.3 Convoy content
- Convoys you create or join (name, invite code, members, roles, destination, timestamps).
- Messages, road reports (type, description, coordinates, timestamps), checkpoints, and PTT
  presence/status created in a convoy.
- Other members of the same convoy can see your name, vehicle info, membership role, online
  status and shared location while you are a member.

### 1.4 Device, audio and diagnostics
- **Microphone** is used only when you actively use a voice/PTT feature; audio permission is
  requested in-app. CONVOY does not record audio in the background.
- **Notifications and foreground service** while location tracking is active, so Android can show
  the required ongoing tracking notification and keep the service alive.
- **Crash and diagnostic data** in Release builds when Firebase Crashlytics is configured (e.g.
  crash stack traces, device model, OS version, app version, diagnostic identifiers). Debug builds
  do not send crash reports. We do not use advertising identifiers or third-party ad networks.
- **Local session storage** on your device: your profile and sign-in state (SharedPreferences
  `convoy_auth`), convoy/invite-code/active-convoy data (SharedPreferences `convoy_local_db`, used
  in local mode and as a cache), and your avatar image in app-private storage.

## 2. How we use data

| Purpose | Data used |
| --- | --- |
| Run your account, guest sessions, account recovery and Facebook linking | Account ID, Facebook login data, profile fields, avatar |
| Create/join convoys and show member lists, destinations and invite codes | Convoy content, profile data |
| Live map, separation warnings, routing and nearby stations | Location, map coordinates |
| Convoy chat, road reports, checkpoints and voice (PTT) | Convoy content, microphone audio when used |
| Keep the app reliable and fix crashes | Crash/diagnostic data (Release, Firebase configured) |
| Account deletion and data cleanup | Account ID, membership index |

We do **not** sell personal data, show ads, or use your data for advertising.

## 3. Service providers and sharing

CONVOY relies on the following providers only to operate the features above:

- **Google Firebase** (Authentication, Realtime Database, Crashlytics) — stores account IDs,
  profile, convoy content, shared locations and crash reports. Google processes this data under
  its own terms and privacy policy.
- **Facebook Login (Meta)** — only if you choose "Continue with Facebook" or "Link Facebook". We
  receive the sign-in result/token and basic profile data from Facebook; no data is posted to
  Facebook.
- **OpenStreetMap / Esri map tiles (osmdroid)** — requests for map tiles include your network
  (IP) address and a CONVOY User-Agent; we do not send your identity or precise location in tile
  requests.
- **OSRM routing and Overpass API** — receive only the coordinates required for a route or nearby
  station query.
- **Other convoy members** — by design, members of your convoy can see your shared location and
  the convoy content you create while you are a member.

We may also disclose data if required by law or to protect the safety and rights of users.

## 4. Storage, security and retention

- Data in cloud mode is stored in Google Firebase (Realtime Database and Authentication). Data
  in local mode is stored only on your device.
- Communication with Firebase, Facebook and the map/routing/POI services uses HTTPS/TLS where
  supported. Device backups are disabled for CONVOY (`allowBackup=false`) so your sign-in session
  is not included in Android cloud backups.
- Firebase Realtime Database is protected by server-side security rules that restrict convoy data
  to convoy members and restrict each user's profile and membership index to that user.
- Location records are overwritten with the latest position and removed on leave/disconnect.
  Messages, reports and checkpoints remain in the convoy until the convoy is disbanded or you
  delete them/your account. Crash reports are retained according to Firebase Crashlytics
  retention settings.

## 5. Deleting your data and choices

- **Permissions:** you can deny or revoke location, microphone and notification permissions in
  Android Settings; features that need them will be limited, but the rest of the app still works.
- **Sign out:** clears your local session and signs out of Firebase Auth on the device.
- **Delete Account & Data** (Profile screen): permanently deletes your account. In cloud mode the
  app first removes your data footprint from the Realtime Database — your messages, road reports,
  checkpoints and PTT status in each convoy, your membership (leadership is transferred to another
  member if you are a leader; a convoy is deleted with its invite code and data if you are the
  last member), your `users/{uid}` profile and avatar, and your membership index — and then
  deletes the Firebase Auth user. Local session, avatar and convoy storage are wiped. For
  Facebook-linked accounts the app asks you to confirm with Facebook first (required by Firebase
  for account deletion); cancelling leaves your account and data untouched.
- **Uninstall / clear app data:** removes all local data (and, in local mode, is the only copy of
  your data).

## 6. Children

CONVOY is not directed to children under 13 (or the minimum age required in your country). We do
not knowingly collect personal data from children. If you believe a child has used CONVOY, contact
us and we will delete the account and its data.

## 7. International transfers and changes

Firebase and the other providers may process data in countries other than yours; they use
appropriate safeguards under their terms. We may update this policy as features change; the
"Effective date" above will be updated and material changes will be noted in the app's release
notes or repository.

## 8. Contact

For privacy questions or data requests, contact the CONVOY team at **support@convoy.app**.
