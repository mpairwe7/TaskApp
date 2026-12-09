---
status: accepted
date: 2026-12-09
---

# ADR-0003: Live updates over a WebSocket only while the screen is visible

## Context and Problem Statement

Changes made on another device should appear without the user pulling to refresh.
On low-end phones and metered data, an always-open connection costs battery and money.

## Considered Options

* Poll `GET /tasks` every few seconds
* Keep a WebSocket open in a foreground service
* Open a WebSocket only while the task screen is visible, and catch up with a pull on every reconnect

## Decision Outcome

Chosen option: "Open a WebSocket only while the task screen is visible, and catch up with a pull on every reconnect".
`TaskEventsClient.connect()` opens `/events` and reconnects with exponential backoff (1 s to 60 s, with jitter).
The ViewModel collects it with `SharingStarted.WhileSubscribed(5_000)`, so the socket closes 5 seconds after the screen goes away and survives a screen rotation.
Each time the socket reconnects, the repository asks WorkManager for a sync, which pulls anything missed while it was down.

### Consequences

* Good, because a backgrounded app holds no open connection.
* Good, because a missed event costs nothing: the next pull by cursor fills the gap.
* Bad, because changes made elsewhere don't reach the phone while the app is closed. Push notifications (FCM) would cover that if it mattered.

## Confirmation

`ServerTest` checks that a change pushed through REST arrives on another client's live feed.
`BackoffTest` pins the reconnect delays.
