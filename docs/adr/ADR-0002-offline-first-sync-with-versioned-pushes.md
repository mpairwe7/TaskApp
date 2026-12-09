---
status: accepted
date: 2026-12-09
---

# ADR-0002: Offline-first sync with versioned pushes and last-write-wins

## Context and Problem Statement

Users edit tasks on phones that lose their network often, sometimes in the middle of a request.
Edits must never be lost, a retried request must not create a duplicate, and two devices editing the same task must end up with the same result.

## Considered Options

* Online-only: send each edit straight to the server and show an error when offline
* Offline-first with a pending flag, version-checked pushes, and last-write-wins on conflict
* Offline-first with field-level merging or CRDTs

## Decision Outcome

Chosen option: "Offline-first with a pending flag, version-checked pushes, and last-write-wins on conflict".

* Every edit is written to Room with `pending = true`. WorkManager uploads pending rows when there is a connection, retrying with exponential backoff.
* The server gives each accepted write the next number from one counter. That number is the task's `version` and also the cursor for `GET /tasks?since=n`.
* A push carries `baseVersion`. If the server's copy has moved on, it answers `409` with that copy. The phone keeps whichever edit has the later `updatedAt`; a tie goes to the server.
* Pulled or live server copies never overwrite a row that still has unsent edits.
* All three rules run inside Room transactions, so a user edit that lands mid-sync is never overwritten.

### Consequences

* Good, because the app behaves the same online and offline, and the pending count shows what hasn't been sent yet.
* Good, because the sync is idempotent. Retrying after a lost response settles on the server's copy (same edit, same timestamp) instead of duplicating it.
* Bad, because last-write-wins is decided by the device's clock. A phone with a badly wrong clock can win or lose conflicts it shouldn't. For a single-owner task list that is acceptable; shared lists would need server time or field-level merging.
* Bad, because deletes are kept as tombstones on the server forever. Production use would need compaction.
* Neutral, because the demo server keeps state in memory. A client whose cursor is ahead of the server (after a restart) is sent everything again.

## Confirmation

`SyncerTest` covers lost responses, conflicts in both directions, edits made while a push is in flight, pull-versus-pending, and failed syncs.
`ConflictsTest` and `InMemoryTaskStoreTest` pin the rules in `shared`.
