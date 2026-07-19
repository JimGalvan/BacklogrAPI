# Ticket 11: Organize the backend by bounded context

**Status:** Completed (2026-07-19)

## Goal

Replace the horizontal top-level package layout (`controller`, `core`, `domain`,
`repository`, and `services`) with feature-owned packages so that each Backlogr
business capability owns its API, application logic, domain types, persistence,
and external-provider adapters.

## Contexts

- `accounts`: authentication and users
- `workspaces`: workspaces and membership
- `onboarding`: the cross-context onboarding workflow
- `connections`: provider configuration, authorization connections, and targets
- `sources`: source repositories and repository-provider adapters
- `tickets`: tickets and work-item-provider adapters
- `intelligence`: AI orchestration and model-provider adapters
- `common`: HTTP, persistence, security, and other genuinely shared infrastructure

## Scope

- Move Java classes into the context that owns them.
- Retain the existing `controller`, `core`, `domain`, and `repository` layers
  inside each context for this first structural pass.
- Keep REST paths, request/response payloads, entity mappings, and database
  migrations unchanged.
- Remove the legacy `IntegrationController`, `IntegrationCore`, and integration
  DTOs, which duplicate the provider-neutral Connections model.
- Keep provider-specific implementations next to the consuming context.
- Update tests to use the new packages.

## Acceptance criteria

- No business code remains under the old top-level `controller`, `core`,
  `domain`, `repository`, `services`, `config`, `filter`, or `prompts` packages.
- The `common` package contains no ticket, connection, source, workspace, or AI
  business concepts.
- Existing REST endpoint paths and persistence mappings are unchanged.
- No runtime references to the legacy Integration slice remain.
- The application and test sources compile.
- The complete backend test suite passes.

## Out of scope

- Renaming `core` to `application`.
- Introducing separate Gradle modules.
- Changing the database schema or REST contracts.
- Implementing GitHub App onboarding.
