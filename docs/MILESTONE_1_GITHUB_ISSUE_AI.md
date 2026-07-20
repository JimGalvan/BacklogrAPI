# Milestone 1: GitHub Issue AI for the MVP

> Status: planned
>
> Target: MVP demo
>
> Depends on: GitHub App connection, workspace source onboarding, and GitHub Issue import

## 1. Outcome

A user can import a GitHub Issue and run Backlogr's TL;DR, refinement analysis, and test-case generation using the issue title, description, and comments. The experience uses Backlogr's vocabulary and does not imply that repository code was inspected.

This milestone makes the existing ticket-text AI reliable and provider-neutral. It intentionally does not add repository-code grounding or require the Python code-intelligence service.

## 2. Current baseline

- The Angular application calls three authenticated SSE endpoints for TL;DR, refinement, and test cases.
- Ticket keys are URL-encoded, including GitHub keys such as `owner:repository#42`.
- The Quarkus API resolves ticket content through `WorkItemProviderAdapter`.
- The GitHub adapter retrieves the issue and its comments using a short-lived GitHub App installation token.
- `AiCore` sends normalized ticket text directly to Gemini.
- The Python `Code-themed` service is not part of this runtime flow.

Known problems addressed by this milestone:

- TL;DR is disabled by an unconditional frontend return.
- One system prompt still calls every work item a Jira ticket.
- Refinement and test-case prompts contain a hardcoded test application's domain and stack.
- AI behavior is not covered end to end with a GitHub Issue.
- The UI does not clearly distinguish ticket-only analysis from future code-grounded analysis.

## 3. Scope

### 3.1 Provider-neutral prompt context

Use operation-specific ticket context rather than one shared provider-shaped payload:

- TL;DR and refinement receive the title, description, and comments.
- Test-case generation additionally receives priority and tags because its system prompt uses them for risk prioritization.
- Comments retain stable IDs, author names, emails, and timestamps so decisions can be attributed, ordered, and referenced by the UI.
- Provider, repository, connection, workspace, source, and internal ticket identifiers are not sent to the model.

The prompt must not claim knowledge of the repository, architecture, implementation, or product domain unless that information is present in the ticket itself.

### 3.2 Remove hardcoded application context

Remove the digital-menu/Django application profile from refinement and test-case prompts. No replacement application profile is introduced in this milestone.

Future source profiles belong to Milestone 2 and must be retrieved from workspace sources rather than committed as constants.

### 3.3 Enable the three MVP AI experiences

- Re-enable TL;DR in the summary tab.
- Preserve refinement's two-pass analysis and streamed reviewer response.
- Preserve streamed test-case generation.
- Keep the browser connected only to the Quarkus API.
- Present actionable loading, empty, provider-access, AI-unavailable, and malformed-response states.

### 3.4 Align response contracts

Confirm and test the response formats already expected by the frontend:

- TL;DR: `<tldr>` wrapper with optional comment references.
- Refinement: the JSON structure consumed by `RefinementAnalysisResponse`.
- Test cases: the JSON structure consumed by `TestCasesResponse`.

Remove contradictions between first-pass/reviewer prompt wording, such as describing a plain-text result as JSON.

### 3.5 Focused observability

Log correlation-safe operational facts without logging ticket bodies, comments, credentials, or model prompts:

- Workspace ID.
- Ticket database ID or normalized key.
- Requested AI operation.
- Model provider and model name.
- Duration and success/failure category.

## 4. Runtime flow

```mermaid
sequenceDiagram
    actor User
    participant Web as Angular
    participant API as Quarkus API
    participant GitHub as GitHub API
    participant LLM as Gemini

    User->>Web: Run ticket insight
    Web->>API: GET workspace AI endpoint with JWT
    API->>API: Authorize workspace membership
    API->>GitHub: Fetch issue and comments with installation token
    GitHub-->>API: Normalized ticket context
    API->>LLM: Provider-neutral ticket prompt
    LLM-->>API: Generated tokens
    API-->>Web: SSE stream
    Web-->>User: TL;DR, refinement, or test cases
```

## 5. Non-goals

- Calling the Python code-intelligence service.
- Reading repository trees or files.
- Embeddings, vector search, or repository profiling.
- Associating a ticket with one repository.
- Jira implementation work.
- Figma or other non-code source intelligence.
- Model-provider selection UI.
- Persisting generated AI responses.

## 6. Proposed implementation tickets

### M1.1 — Make ticket prompts provider-neutral

Remove Jira wording and hardcoded application context. Each AI operation sends only the ticket fields required by its active system prompt.

Acceptance criteria:

- No active prompt describes every work item as Jira.
- No prompt contains the test application's domain or technology stack.
- Missing optional fields do not produce `null` noise or invented facts.
- Prompt tests cover a GitHub Issue with and without comments.

### M1.2 — Stabilize AI response contracts

Align system prompts, Java orchestration, SSE output, and frontend parsers for all three operations.

Acceptance criteria:

- Refinement and test-case responses deserialize into their existing frontend models.
- A malformed model response produces an actionable UI error.
- Stream cancellation stops the browser request.
- Model or provider failure does not leave the UI indefinitely loading.

### M1.3 — Enable TL;DR and clarify ticket-only analysis

Remove the disabled execution path and update copy so users understand that the result is based on the ticket and comments.

Acceptance criteria:

- TL;DR can be run from a GitHub Issue detail screen.
- Comment references scroll to the corresponding imported comment in the ticket detail when present.
- The UI does not claim that connected source code was analyzed.

### M1.4 — Add GitHub Issue AI integration coverage

Exercise the authenticated flow from an imported GitHub Issue through the AI orchestration boundary using deterministic model stubs.

Acceptance criteria:

- Tests cover open and closed issues, empty descriptions, no comments, and multiple comments.
- Tests cover encoded GitHub ticket keys on all three endpoints.
- Workspace membership and missing/revoked connections are rejected.
- No test requires live GitHub or Gemini credentials.

## 7. Validation matrix

| Scenario | TL;DR | Refinement | Test cases |
|---|---:|---:|---:|
| Open issue with description and comments | Required | Required | Required |
| Closed issue | Required | Required | Required |
| Empty description | Graceful | Graceful | Graceful |
| No comments | Graceful | Graceful | Graceful |
| GitHub connection revoked | Actionable failure | Actionable failure | Actionable failure |
| AI provider unavailable | Actionable failure | Actionable failure | Actionable failure |
| User is not a workspace member | Forbidden | Forbidden | Forbidden |
| User cancels the stream | Stops request | Stops request | Stops request |

## 8. Demo acceptance criteria

The milestone is complete when a clean demo account can:

1. Connect the GitHub App.
2. Add a GitHub repository as the default workspace source.
3. Import a public GitHub Issue.
4. Open the imported ticket.
5. Run TL;DR, refinement, and test-case generation successfully.
6. See results that are grounded only in the issue and comments.
7. Recover cleanly from a model or connection failure.

## 9. Exit and handoff to Milestone 2

Milestone 1 must not introduce temporary repository claims or direct browser access to `Code-themed`. Milestone 2 begins from the stable provider-neutral ticket context and adds source-derived context through a protected backend boundary.

See [MILESTONE_2_CODE_GROUNDED_AI.md](MILESTONE_2_CODE_GROUNDED_AI.md) and [ARCHITECTURE.md](ARCHITECTURE.md).
