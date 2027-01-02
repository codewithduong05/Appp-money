# Audit of version 1.0

Baseline at commit `cc3df5c`: the debug build, 6 unit tests, 3 rules tests and lint (0 errors) passed. None of them
covered balances, migrations, backup or sign-in.

Kotlin/Compose, MVVM with one view model for everything, Room version 2, Firebase Auth and Firestore. Structure and
visual design were sound, so the app was upgraded in place.

## Critical

| # | Defect | Root cause |
|---|---|---|
| 1 | Google Sign-In never works with CI builds | Only one SHA-1 is registered, but CI generated a random key per build |
| 2 | Sign-in "does nothing" | Play services reports the certificate error as a *cancellation* ("[16] Account reauth failed"), which the app ignored |
| 3 | **A new phone could destroy the cloud backup** | New installs were filled with demo data, signed in silently, and backed up 2.5 s after any change, over the real backup |
| 4 | An interrupted backup left a mix of old and new | Records were overwritten in place, in chunks |
| 5 | Offline backup spins forever and runs later unasked | `batch.commit().await()` does not complete offline |
| 6 | Restore could lose data silently | Reads fell back to an empty cache; unreadable records were skipped; nothing was validated |
| 7 | Deleting a wallet corrupted other wallets | Transfers were deleted without adjusting the other side |

## Financial correctness

- No opening balance, so a wrong balance could be neither detected nor repaired.
- Editing an already deleted transaction still changed the balance. Invalid transfers were recorded but not applied.
- Moving a budget to a category that already had one silently deleted the other.
- Month, day and date picker used the phone's timezone.
- "Đã đồng bộ Google" was shown merely for being signed in.
- Undo created a new record instead of restoring the old one.

## Performance and robustness

- All transactions were held in memory and recomputed on each keystroke; the amount-sorted list was not lazy.
- Every edit rewrote the whole dataset in the cloud.
- The app crashed at launch without `google-services.json`.
- The user's e-mail was written to the log in error reports.

## Security

Rules already isolated users by UID and were kept as the basis. No private keys were found in the repository. Android's
own device backup copied everything including preferences; it now covers the database only, because a copied device id
and sync link would make two phones pose as one.

## Project identity

See "Which project" in [FIREBASE_SETUP.md](FIREBASE_SETUP.md): the configuration is `blablo-4fffb`, not `dbui0025`.
