# Sổ Thu Chi (Appp Money)

Ứng dụng Android quản lý chi tiêu cá nhân bằng tiếng Việt: ví, thu/chi/chuyển ví, danh mục cha–con, ngân sách,
báo cáo, giao dịch định kỳ, mục tiêu tiết kiệm, sao lưu và đồng bộ qua Firebase. Dùng được hoàn toàn ngoại tuyến;
đăng nhập Google chỉ cần cho sao lưu và đồng bộ.

Kotlin · Jetpack Compose · Room · Firebase Auth + Firestore · WorkManager. Android 7.0 (API 24) trở lên.

## Build

Needs JDK 21 and the Android SDK platform `android-37.0`. Debug builds are signed with `debug.keystore` in the
project root (not in git). Use the key registered in Firebase, or create one to build without Google Sign-In:

```sh
keytool -genkeypair -keystore debug.keystore -storepass android -alias androiddebugkey -keypass android \
  -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Android Debug,O=Android,C=US"
./gradlew :app:assembleDebug
```

Without `app/google-services.json` the app still builds and runs, with cloud features switched off.

## Documentation

| File | Content |
|---|---|
| [docs/FIREBASE_SETUP.md](docs/FIREBASE_SETUP.md) | **What the owner must do** before sign-in, backup and sync work |
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | Layers, data model, backup and sync protocols |
| [docs/TESTING.md](docs/TESTING.md) | How to run each test suite, manual checks, release checklist |
| [docs/PROJECT_AUDIT.md](docs/PROJECT_AUDIT.md) | State of the app before 2.0 and the defects found |
| [docs/UPGRADE_PROGRESS.md](docs/UPGRADE_PROGRESS.md) | Phase status, decisions, results, remaining issues |
| [docs/IMPLEMENTATION_PLAN.md](docs/IMPLEMENTATION_PLAN.md) | Order of work and reasoning |
| [docs/CHANGELOG.md](docs/CHANGELOG.md) | User-visible changes |
