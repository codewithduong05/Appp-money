# Firebase setup

Local features need none of this. Sign-in, backup and sync need **every** step of section 1.

## Which project

The app is configured for the project in `app/google-services.json`:

| | |
|---|---|
| Project ID | `blablo-4fffb` |
| Android package | `com.aistudio.sothuchi.vntrkq` |
| Firestore database | `ai-studio-android-cashflow-3e0dd145-461d-411c-895f-8a210d9bc77f` (a *named* database, set in `res/values/strings.xml`; the project has no `(default)` database) |

The upgrade request named the project "dbui0025". That id appears nowhere in this repository, its history or the
`google-services.json` supplied by the owner, so the configuration was left as it is. Check in Firebase Console →
Project settings whether `dbui0025` is only the display name of `blablo-4fffb`. If it is a different project, see section 3.

## 1. Required, once

### 1a. Register the certificate that signs your APK

Google Sign-In accepts only an app signed with a registered certificate. The project currently knows one SHA-1,
`e6:42:cc:a5:0c:d1:28:38:bb:44:16:a0:05:13:d7:3c:c2:dd:d4:4b`. CI used to generate a new random key for each
build, so its APKs could never sign in and could not update each other.

If you have the keystore with that SHA-1, use it. Otherwise create one with the command in the README.

1. Read its fingerprints: `keytool -list -v -keystore debug.keystore -storepass android`
2. Firebase Console → Project settings → Your apps → Android app → **Add fingerprint**: add SHA-1 and SHA-256.
3. Download the new `google-services.json` and replace `app/google-services.json`.
4. GitHub → repository Settings → Secrets and variables → Actions → New repository secret `DEBUG_KEYSTORE_BASE64`,
   with the output of `base64 -w0 debug.keystore` (macOS: `base64 -i debug.keystore`).

Keep a copy of the keystore. Losing it means installed copies can no longer be updated. Register the release
key's fingerprints too, and for Google Play also those under Play Console → App integrity.

The workflow prints the fingerprints of each APK in its run summary.

### 1b. Enable Google sign-in

Firebase Console → Authentication → Sign-in method → **Google** → Enable, choose a support e-mail.

### 1c. Publish the security rules

The rules currently live in the project do not know the 2.0 data format. **Until the new rules are published, backup
and sync fail with a permission message**; local data is not affected.

```sh
npm ci
npx firebase login
npx firebase deploy --only firestore:rules --project blablo-4fffb
```

`firebase.json` already targets the named database. Backups made by 1.0 remain readable, and installs of 1.0 can
still write theirs.

### 1d. Try it on a phone

Follow "Manual check on a phone" in [TESTING.md](TESTING.md). Google's own sign-in screen cannot be tested automatically.

### 1e. Moving data out of version 1.0

If Android answers "App not installed" or `INSTALL_FAILED_UPDATE_INCOMPATIBLE`, the installed copy was signed with another
key. **Uninstalling it deletes its data.** Debug APKs allow the database to be copied first, from a computer with USB
debugging enabled. The upgrade of a version 1.0 database is covered by tests; this copy procedure has not been tried on a phone.

```sh
P=com.aistudio.sothuchi.vntrkq
adb shell am force-stop $P
adb exec-out run-as $P tar c databases > sothuchi.tar
tar tvf sothuchi.tar              # must list databases/so_thu_chi.db with a size above 0; otherwise stop here
adb uninstall $P
adb install app-debug.apk         # the new APK; do not open it yet
adb push sothuchi.tar /data/local/tmp/
adb shell run-as $P tar xf /data/local/tmp/sothuchi.tar
adb shell rm /data/local/tmp/sothuchi.tar
```

Open the app, compare the balances, and keep `sothuchi.tar` until you are sure.

## 2. Messages and their causes

| Message in the app | Cause |
|---|---|
| "chứng chỉ ký (SHA-1) chưa được đăng ký" | Step 1a: the APK is signed with another key, or `google-services.json` is older than the fingerprint |
| "Đăng nhập Google chưa được bật" | Step 1b |
| "Thiếu cấu hình đăng nhập Google" | `google-services.json` has no web client; repeat 1b, then download it again |
| Permission message on backup or sync | Step 1c |
| "Không tìm thấy tài khoản Google" | No Google account on the phone |

## 3. Moving to another project

1. Register the Android app `com.aistudio.sothuchi.vntrkq` there, with fingerprints (1a), and replace `google-services.json`.
2. Create a Firestore database. Put its id in `firestore_database_id` (`strings.xml`) and in `firebase.json`.
3. Do 1b and 1c for the new project.

Accounts and backups do not move along: user ids differ between projects. Each user keeps their data by updating
the app over the existing installation and making a new backup.

## 4. Security and cost

- Data is owned by the Firebase UID. Each user can only reach `users/{their uid}`; everything else is denied.
- Rules check types, ranges, server timestamps and revisions. They cannot check that a transaction's wallet exists,
  because related records are written in the same transaction; the app validates that before every restore.
- The API key in `google-services.json` is an identifier, not a secret; the rules protect the data. Restricting
  the key to this package and certificate in Google Cloud Console is still a good idea.
- A backup writes each record once and later deletes the previous copy: with 5,000 transactions roughly 5,000 writes
  and 5,000 deletes. The free daily quota (20,000 writes) is shared by all users. Sync only writes what changed.
