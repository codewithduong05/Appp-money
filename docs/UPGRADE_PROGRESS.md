# Upgrade progress

Last verified: 2027-01-02.

- [x] Phase 0: audit and baseline
- [x] Phase 1: architecture and data safety
- [x] Phase 2: financial engine
- [x] Phase 3: transactions
- [x] Phase 4: dashboard
- [x] Phase 5: budgets
- [x] Phase 6: reports
- [!] Phase 7: Google sign-in. Code finished and tested on the Auth emulator; real sign-in waits for the owner (below)
- [!] Phase 8: backup and restore. Same: tested on the emulator, needs the new rules published
- [!] Phase 9: sync. Same
- [!] Phase 10: security rules. Written and tested, **not published**
- [x] Phase 11: interface and accessibility, except a TalkBack check on a phone
- [x] Phase 12: recurring, goals, export/import. Attachments (optional) were not built
- [x] Phase 13: performance, by design and query changes; not profiled on a phone
- [x] Phase 14: tests and builds. The changed CI workflow itself has not run yet
- [x] Phase 15: documentation

## Results

| Check | Result |
|---|---|
| Baseline before the work | Debug build OK, 6 unit tests, 3 rules tests, lint 0 errors |
| All unit, database, migration, sync and UI tests, with the Firebase emulators | 64 of 64 passed, 0 skipped |
| of which production code against Auth + Firestore emulators | 5 of 5 |
| Firestore rules tests | 11 of 11 passed |
| Lint | 0 errors; warnings are dependency updates, unused resources and icon shapes |
| Debug APK, release APK | Built (release signed with a throwaway key) |
| Screens | Inspected as rendered images: light, dark, small screen with 150% text |
| **Real phone, real Google account, live Firebase project** | **Not tested** |

Defects found by these tests and fixed: every JSON import, safety copy and conflict recovery failed; sign-out could hang on
a credential provider that never answers.

## Decisions

Design decisions are explained in [ARCHITECTURE.md](ARCHITECTURE.md). Those the owner may want to revisit:

- The Firebase project stays `blablo-4fffb`; `dbui0025` was not found anywhere.
- New installs start empty instead of with demo data.
- No automatic sign-in, and no automatic backup before the first manual one.
- CI takes its signing key from a secret and warns when it is missing.

## Files changed

- Data and cloud: `data/**`, `domain/**`, `work/**`, `SoThuChiApplication.kt`, Room schema 3
- Interface: `ui/**`, `MainActivity.kt`
- Firebase: `firestore.rules`, `firestore.test.js`, `firebase.json`, `firebase-blueprint.json`
- Build: `app/build.gradle.kts`, `gradle/libs.versions.toml`, `package.json`, `.github/workflows/android-apk.yml`
- Tests: `app/src/test/**`

## Owner actions

Details in [FIREBASE_SETUP.md](FIREBASE_SETUP.md).

1. Register the SHA-1 and SHA-256 of the signing key, download `google-services.json` again, add the `DEBUG_KEYSTORE_BASE64` secret.
2. Enable Google in Firebase Authentication.
3. Publish `firestore.rules`.
4. Do the manual check on a phone ([TESTING.md](TESTING.md)).
5. Confirm whether `dbui0025` is another name for `blablo-4fffb`.

## Remaining issues

- Conflict resolution by "later edit" depends on correct phone clocks. The replaced version stays recoverable.
- **Do not uninstall version 1.0 to install 2.0 before copying its data.** An APK from CI was signed with a random key, so
  Android refuses to update it, and uninstalling deletes the data. Version 1.0 has no export; see "Moving data out of
  version 1.0" in FIREBASE_SETUP.md.
- Sync runs on changes, on opening the app and periodically, not through push messages.
- Code shrinking is off in release builds, as before.
