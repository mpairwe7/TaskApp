# User-flow, UX and robustness audit: TaskApp

Review date: 10 December 2026. Method: [audit-prompt.md](audit-prompt.md). Every finding below points at code or a reproducible path; style preferences are left out.

## Flow map

| Flow | Happy path | Ways it can end badly |
|---|---|---|
| Open | Saved tasks show at once | First launch looks empty before Room answers |
| Add, tick, edit, delete | Change saved locally, synced later | Mistaken delete, typo in a title, edit made on two devices |
| Sync | WorkManager uploads when online | Server keeps refusing or failing; retries never succeed |
| Live updates | Changes from other devices appear while open | Socket drops; app in background |

## Findings

| ID | Flow | Gap (as the user experiences it) | Severity | Standard | Fix | Phase | Status |
|---|---|---|---|---|---|---|---|
| TASK-01 | Delete | One tap deleted a task with no way back | High | Undo for destructive actions | Undo snackbar; restore is an ordinary synced edit | 1 | Fixed |
| TASK-02 | Edit | A title couldn't be changed; fixing a typo meant deleting and retyping | High | Core flow completeness | Edit button and dialog with the same title rules | 1 | Fixed |
| TASK-03 | Sync | Uploads that kept failing were retried silently forever | Medium | Visible persistent failure | Status line warns after three WorkManager retries and says changes are safe | 1 | Fixed |
| TASK-04 | Open | "No tasks yet" flashed on launch before saved tasks loaded | Low | Distinct loading and empty states | Progress indicator until the first read | 1 | Fixed |
| TASK-05 | All | Targeted API 35; Google Play requires API 36 for new apps and updates from 31 Aug 2026 | High | Google Play target API policy | compileSdk and targetSdk 36 | 2 | Fixed |
| TASK-06 | Sync | When two devices edit the same task, the older edit is replaced without telling anyone | Medium | Explicit conflict handling | Show "changed on another device" with a way to see the replaced text | 3 | Roadmap |
| TASK-07 | Sync | The demo server has no accounts, so any client can change any task | Medium (demo) | OWASP MASVS-AUTH | Accounts and per-user task ownership | 3 | Roadmap |
| TASK-08 | Sync | The demo server keeps tasks in memory and loses them on restart | Low (demo) | Durable storage | PostgreSQL persistence | 3 | Roadmap |

Tasks are the user's own content, so cloud backup is left on deliberately: restoring them on a new phone is wanted.

## Phase results

**Phase 1.** Undo, rename, sync-failure warning, loading state. Tests: 39 → 45, all passing, including undo, rename, the loading flag, the sync warning, and the repository saving rename and restore as pending edits.

**Review hardening.** Code review found two more gaps, now fixed (45 → 47 tests):
- Two edits made at once, such as a rename and a tick, could undo one another, because each read the task and wrote it back in separate steps. Each edit now changes only its own field on the row as it stands, inside one Room transaction.
- The sync warning disappeared while a retry was running, so a slow attempt hid it. It now stays until the upload succeeds.

**Phase 2.** API 36. Lint: 0 errors. The release APK (1.6 MB) has one native library (Compose graphics path), 16 KB aligned on every ABI.

## Phase 3 roadmap

TASK-06 to TASK-08 above, plus Compose UI and screenshot tests and Baseline Profiles for cold start on low-end phones.

## Sources

- Google Play target API level: [developer.android.com](https://developer.android.com/google/play/requirements/target-sdk), [Play Console Help](https://support.google.com/googleplay/android-developer/answer/11926878)
- 16 KB page sizes: [developer.android.com](https://developer.android.com/guide/practices/page-sizes)
- Offline-first data layer: [developer.android.com](https://developer.android.com/topic/architecture/data-layer/offline-first)
- OWASP MASVS 2.1.0: [OWASP MAS](https://owasp.org/projects/mobile-application-security)
