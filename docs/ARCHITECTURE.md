# Architecture

One module, MVVM, constructor injection by hand (`AppContainer` in `SoThuChiApplication.kt`).

```
ui/screens, ui/sheets, ui/components   Compose, stateless where possible
ui/viewmodel                           Finance, Reports, Tools (rules, goals, files), Account
domain                                 Pure rules: time, validation, recurrence, insights, periods
data/repository/FinanceRepository      The only writer of financial data
data/db, data/dao, data/model          Room, version 3
data/backup                            Snapshot codec/validator, cloud backup, JSON/CSV, safety copies
data/sync                              SyncEngine and its Firestore transport
data/auth, data/cloud                  Google sign-in, Firestore gateway, error translation
work                                   WorkManager: sync, daily backup, recurring transactions
```

Room is the source of truth. Firestore's own disk cache is off: a second store could only serve stale data.

## Money

- Amounts are `Long` VND. Percentages shown to the user are computed with integers.
- **balance = openingBalance + ledger.** Every write recomputes the affected balances inside the same database
  transaction. Nothing is added or subtracted incrementally, so balances cannot drift.
- Editing a wallet's balance changes its opening balance, by the difference typed, and creates no transaction.
- Deleting a wallet deletes its transactions. Money exchanged with other wallets has really moved, so vanished
  transfers are folded into the other wallet's opening balance.
- Transfers have two different wallets and no category, and count in neither reports nor budgets.
- All days and months are Vietnam time (`AppTime`), whatever the phone is set to.

## Recurring transactions

Occurrences are computed from the start date, so the 31st gives 31/1, 28/2, 31/3. The sync id of an occurrence is
derived from rule and date. Running twice, or on two devices, therefore records it once, and deleting one keeps it deleted.

## Backup

`users/{uid}/{wallets,categories,transactions,budgets,recurring,goals,templates}` + `meta/backup`

1. Records are written under a new `snapshotId`, next to the active backup.
2. The server's own count must match.
3. One transaction points `meta/backup` at the new snapshot. This is the moment the backup exists.
4. The superseded snapshot is removed; if that fails, the next backup does it.

An interruption before step 3 leaves the previous backup active and complete. A backup this device neither made nor
restored is never replaced without asking, and automatic backup never replaces one at all.

Restore: download from the server only → decode strictly → check counts, references and balances → show a preview →
save a local safety copy → replace everything in one database transaction, which rolls back unless every balance adds up.

Writes use Firestore transactions, not batches: a batch waits forever offline and is replayed later unasked.

## Sync

`users/{uid}/ledger/{syncId}`: `kind, rev, deleted, data, deviceId, clientUpdatedAt, updatedAt`

Each local record has a row in `sync_records` with state `PENDING → SYNCING → SYNCED`, or `FAILED`/`CONFLICT`, and the
revision it is based on. A write is accepted only if that revision is still current; the rules enforce `rev + 1`.
Pull precedes push, and both can be repeated safely. Deletions stay as tombstones.

| Situation | Result on every device |
|---|---|
| Same content | No conflict |
| Edited on both | The later edit wins; the other version is listed and can be brought back |
| Edited here, deleted there | The edit survives |
| Deleted wallet still in use elsewhere | The wallet comes back |
| Two budgets for one category and month | One survives, the other is listed |

"Later" relies on the phones' clocks. A wrong clock can pick the other version, which is then still recoverable.

Balances are not synchronized; each device recomputes them. The first connection with data on both sides asks: merge,
use the cloud, or use this device. Restoring, importing or resetting switches sync off first, so that the replacement
cannot reach other devices as mass deletions.

## Decisions

- **No foreign keys in Room.** Adding them would need table rebuilds that fail on existing inconsistent rows. The
  repository enforces references instead, in transactions.
- **Navigation stays state-based** with four tabs and sheets; a navigation library would add no value here.
- **Backup and sync are separate.** A backup is a point in time to return to; sync would faithfully copy a mistake.
- **Attachments were not built.** They were optional and need Firebase Storage, which brings its own rules and cost.
