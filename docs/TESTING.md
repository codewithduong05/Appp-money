# Testing

| Suite | Command | Needs |
|---|---|---|
| Unit, database, migration, sync, UI flow | `./gradlew :app:testDebugUnitTest` | JDK 21, Android SDK |
| Firestore rules | `npm ci && npm run test:rules` | Node 20+, Java |
| Auth, backup, sync against real emulators | `npm run test:e2e` | both |
| Lint | `./gradlew :app:lintDebug` | |

The emulator tests are skipped in the first suite, because no emulator is running there. To save pictures of every
screen the UI tests visit: `UI_SCREENSHOTS=/tmp/shots ./gradlew :app:testDebugUnitTest --tests '*.ui.*'`.

## What is covered

- `FinanceRepositoryTest`: balances after create, edit, delete, undo and transfer; identical, large and cross-month amounts; wallet and category deletion; budgets; recurring catch-up
- `MigrationTest`: real version 1 and 2 database files upgraded to 3, with every record and balance kept
- `SnapshotTest`: JSON round trip, damaged files refused, CSV escaping, safety copies
- `SyncEngineTest`: two devices, conflicts, lost confirmations, races, tombstones, merging two used phones
- `FirebaseEmulatorTest`: the production code with the real rules, including access by a stranger and an unreachable server
- `AppFlowTest`, `AccountContentTest`: the real activity, and every state of the account page

## What is not

**Google's account picker, certificate check and real servers.** The emulator accepts a made-up Google token, so these
tests prove the Firebase session, not that Google accepts the app. Do this check before every release.

## Manual check on a phone

1. Install the APK over version 1.0 (if Android refuses, see FIREBASE_SETUP.md 1e; do not just uninstall). Wallets, transactions and balances are as before.
2. Settings → Tài khoản & sao lưu → sign in with Google. Local data is unchanged.
3. Back up. The time and counts appear. In Firestore, `users/{uid}/meta/backup` has the same counts.
4. Close and reopen the app: still signed in.
5. On a second phone: install, sign in, try to back up. The app must ask before replacing the backup. Restore instead, and compare.
6. Turn sync on, on both phones. Add a transaction on each, and compare.
7. Switch to airplane mode, edit, back up. An error with "Thử lại" appears; it works once back online.
8. Turn on TalkBack and add a transaction.

## Release checklist

- [ ] FIREBASE_SETUP.md section 1 is done, including the release key's fingerprint
- [ ] New rules are published **before** the app is distributed
- [ ] All suites above pass, and CI is green
- [ ] Manual check is done on a phone with the release-signed build
- [ ] `versionCode` raised, CHANGELOG.md updated
- [ ] If the Room version changed: a migration and a test for it exist, and `app/schemas` is committed
- [ ] Release keystore is backed up outside the repository
- [ ] `KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD` set, then `./gradlew :app:bundleRelease`
- [ ] Privacy policy and Google Play data safety form mention e-mail, name and financial records stored in Firebase
