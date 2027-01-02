# Implementation plan

Each step makes the next one safe: synchronizing wrong balances would only spread them.

| Priority | Goal | Done when |
|---|---|---|
| P0 | Audit, baseline, protect data | Baseline recorded; automatic overwriting of backups removed |
| P1 | Financial correctness | Balances derived from the ledger; additive migration tested from versions 1 and 2 |
| P2 | Google sign-in | Explicit sign-in only, real errors shown, tested against the Auth emulator |
| P3 | Backup and restore | Atomic activation, validated restore, tested against the Firestore emulator |
| P4 | Sync | Revisions, tombstones, conflict log; two-device tests |
| P5 | Transaction, wallet and budget workflows | UI test records, duplicates, deletes and restores a transaction |
| P6 | Dashboard, reports, design | Screens inspected in light, dark, small screen with 150% text |
| P7 | Recurring, goals, export/import | Round-trip and catch-up tests |
| P8 | Performance, CI, documentation | Lint, all tests and a release build pass |

Ground rules: no destructive migration, no fabricated configuration, no cloud overwrite without a decision, no success
message before the server confirmed. Status is in [UPGRADE_PROGRESS.md](UPGRADE_PROGRESS.md).
