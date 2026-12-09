---
status: accepted
date: 2026-12-09
---

# ADR-0001: Layered MVVM with a shared Kotlin Multiplatform core

## Context and Problem Statement

The app needs a UI layer that is easy to test, a data layer that can change (Room today, something else later), and sync rules that the Android app, the server and a future iOS app all agree on.
Where should each piece live, and how do the layers depend on each other?

## Considered Options

* Single Android module, with the ViewModel calling Room and Ktor directly
* MVVM with a domain interface, with the domain and sync rules in a Kotlin Multiplatform `shared` module
* MVVM with use-case classes for every action, plus Hilt for dependency injection

## Decision Outcome

Chosen option: "MVVM with a domain interface, with the domain and sync rules in a Kotlin Multiplatform `shared` module".
The UI depends only on `TaskRepository` (domain) and renders one `TasksUiState`.
`shared` holds the model, the protocol, the conflict rules, and the Ktor REST and WebSocket clients, and builds for the JVM and iOS.
The Android data layer (Room, WorkManager) implements the domain interface.
Dependencies are wired by hand in `AppContainer`.

### Consequences

* Good, because `TasksViewModel` is tested with a fake repository, and the sync engine is tested against the server's own `InMemoryTaskStore`.
* Good, because the server and the clients use one implementation of the conflict rule, so they cannot drift apart.
* Good, because an iOS app can reuse `shared` as the `TaskShared` framework without rewriting networking or sync rules.
* Bad, because one-line use-case classes were left out, so a team that expects them will need to add them as the domain grows.
* Bad, because wiring by hand stops scaling once there are several screens. Hilt would be the next step.

## Confirmation

`TasksViewModelTest` exercises the ViewModel through the domain interface only.
CI runs the `shared` tests on the JVM (Linux) and on the iOS simulator (macOS).
