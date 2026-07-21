# Milestone 3: Refinement Findings and Relevant Files

> Status: in progress — Features 1 and 2 implemented; integration review pending
>
> Target: demo MVP
>
> Depends on: ticket media context, ready workspace sources, ticket-to-source selection, and code-intelligence retrieval

## 1. Outcome

Backlogr will deliver two related ticket-insight features:

1. **Relevant Files** replaces Test Cases with a read-only view of the indexed source excerpts most relevant to the current ticket.
2. **Refinement Findings** replaces Refinement Analysis with zero to five atomic, evidence-backed decisions that make a ticket easier to implement and test.

Relevant Files is implemented first because it exposes the code evidence Backlogr is using. Refinement Findings can then cite that same evidence without presenting opaque or unverifiable claims.

Every phase ends at a testable review gate. The next phase starts only after the current phase is reviewed.

## 2. MVP principles

1. When evidence is weak, omit the result instead of producing a speculative one.
2. Ticket descriptions, comments, screenshots, and explicitly selected ready sources are the only allowed context.
3. Relevant Files is deterministic retrieval, not another generative-AI operation.
4. A relevant excerpt is not proof of a code dependency or call relationship.
5. Do not display vector similarity as an AI confidence percentage.
6. Keep provider-specific access behind adapters and provider names out of feature contracts.
7. The browser calls only the Quarkus API; the Python intelligence service remains internal.
8. The MVP may show an indexed excerpt without claiming that it is the complete current source file.

## 3. Feature 1: Relevant Files

### 3.1 User experience

The Insights panel replaces the **Test Cases** tab with **Relevant Files**.

The tab displays:

- the number of unique relevant files;
- the selected source name and indexed revision;
- a file-type badge derived from the path extension;
- the provider-neutral file path;
- one or two relevant indexed excerpts per file;
- an expandable, read-only monospace excerpt viewer;
- a **Refresh relevance** action;
- explicit no-source, indexing, no-results, and retrieval-error states.

The first version is a list, not the route-to-service-to-model graph shown in the design exploration. Backlogr cannot truthfully label relationships as `DIRECT` or `INFERRED` until it has symbol/dependency evidence beyond semantic similarity.

### 3.2 Public API

Add the endpoint to the existing workspace/ticket routes rather than creating a provider-specific controller:

```http
GET /api/v1/workspaces/{workspaceId}/tickets/{ticketKey}/context/relevant-files
```

Proposed response:

```json
{
  "grounding": "TICKET_AND_CODE",
  "files": [
    {
      "sourceId": "uuid",
      "sourceName": "backlogr-api",
      "revision": "abc123",
      "path": "src/main/java/com/backlogr/tickets/core/TicketCore.java",
      "matches": [
        {
          "startLine": null,
          "endLine": null,
          "excerpt": "indexed text relevant to the ticket"
        }
      ]
    }
  ],
  "warnings": []
}
```

The public response must not expose provider credentials, internal vector IDs, raw embedding distances, or Python-service implementation details.

### 3.3 Retrieval policy

- Use the authenticated ticket and workspace.
- Use only source IDs explicitly selected for that ticket.
- Ignore sources that are not ready.
- Build the semantic query from the same ticket title, description, comments, and metadata used by analysis.
- Request a bounded set of chunks from the existing internal `/internal/v1/retrieve` contract.
- Group results by `sourceId + revision + path`.
- Preserve the highest-relevance file ordering.
- Return at most eight unique files.
- Return at most two excerpts per file.
- Preserve retrieval warnings in a user-safe form.

The Python service already returns source ID, source name, revision, path, excerpt text, optional line range, and score. The initial implementation should reuse this contract without adding another model call.

### 3.4 Viewer limitation

The MVP viewer displays indexed excerpts. It does not promise a lossless reconstruction of the entire file because:

- the current index stores overlapping chunks;
- line ranges are not currently populated for every chunk;
- indexing policies may truncate very large files or repositories;
- Redis file-content caching is not durable file storage.

A complete-file viewer would require either durable revision-scoped file storage or an authenticated exact-file fetch through the source adapter. That is deferred.

### 3.5 Relevant Files acceptance criteria

- A workspace member can retrieve relevant files for a ticket.
- Results use only the ticket's selected ready sources.
- Duplicate chunks from the same file appear under one file entry.
- No more than eight unique files and two excerpts per file are returned.
- The UI safely escapes source text and never renders it as HTML.
- The UI handles no selected source, source not ready, no result, and service failure.
- Refreshing relevance does not start a new indexing job.
- No AI request is made to render Relevant Files.

## 4. Feature 2: Refinement Findings

### 4.1 User experience

The Insights panel renames **Refinement Analysis** to **Refinement Findings**.

An analysis returns zero to five findings ordered by likely implementation impact. Every finding is understandable without reading a long narrative and contains:

- category;
- short title;
- specific problem;
- one to three evidence references;
- the exact decision needed;
- the smallest recommended ticket change;
- a verification rule;
- a grounding label of `TICKET` or `TICKET_AND_CODE`.

The MVP actions are:

- **Copy proposed change**;
- **Re-analyze**.

When no supported gaps exist, the UI displays: **No significant refinement gaps found.**

### 4.2 Finding categories

Use a fixed provider-neutral set:

- `MISSING_ACCEPTANCE_CRITERION`
- `AMBIGUOUS_BEHAVIOR`
- `CONTRADICTION`
- `MISSING_EDGE_CASE`
- `DATA_OR_MIGRATION_BEHAVIOR`
- `API_OR_COMPATIBILITY_RISK`
- `SCOPE_OR_DEPENDENCY_GAP`
- `TESTABILITY_GAP`

Categories organize evidence; they must not force the model to produce one finding per category.

### 4.3 Proposed response contract

```json
{
  "summary": "Two decisions need clarification before implementation.",
  "grounding": "TICKET_AND_CODE",
  "findings": [
    {
      "id": "RF-01",
      "category": "DATA_OR_MIGRATION_BEHAVIOR",
      "title": "Existing survey data behavior is undefined",
      "problem": "The ticket removes Surveys without specifying what happens to existing records.",
      "evidence": [
                {
                  "type": "TICKET_DESCRIPTION",
                  "label": "Ticket description",
                  "excerpt": "Remove Surveys.",
                  "commentId": null,
                  "imageNumber": null,
                  "sourceId": null,
                  "sourceName": null,
                  "path": null
                },
                {
                  "type": "SOURCE_FILE",
                  "label": "Survey model",
                  "excerpt": "public class Survey",
                  "commentId": null,
                  "imageNumber": null,
                  "sourceId": "uuid",
                  "sourceName": "survey-api",
                  "path": "src/models/Survey.cs"
                }
      ],
      "decisionNeeded": "Should existing records be retained, hidden, or deleted?",
      "recommendedChange": {
        "type": "CLARIFYING_QUESTION",
        "text": "What should happen to existing Survey and SurveyResponse records?"
      },
      "verificationRule": "The ticket explicitly defines retention and existing URL behavior."
    }
  ]
}
```

Allowed evidence types for the MVP:

- `TICKET_DESCRIPTION`
- `COMMENT`
- `IMAGE`
- `SOURCE_FILE`
- `SOURCE_PROFILE`

Allowed recommended-change types:

- `CLARIFYING_QUESTION` when the intended behavior is unresolved;
- `ACCEPTANCE_CRITERION` only when supplied evidence already establishes the intended behavior.

The server assigns `RF-01` style IDs, overrides grounding from the actual retrieval result, enriches
source evidence with the selected source ID, and discards evidence references it cannot validate.
The existing refinement route returns the completed JSON response instead of an SSE token stream:

```http
GET /api/v1/workspaces/{workspaceId}/ai/tickets/{ticketKey}/refinement
```

### 4.4 AI behavior

Keep the existing two-pass analysis/reviewer approach, but replace the old grouped response with the atomic findings contract.

The analysis must:

- use only supplied ticket and selected-source context;
- keep comment IDs and author/email metadata available when relevant;
- include ticket screenshots through the existing multimodal prompt contract;
- produce one unresolved decision per finding;
- provide evidence for every displayed finding;
- prefer fewer high-impact findings;
- remove duplicates and already-resolved questions;
- return zero findings when evidence is insufficient;
- never invent filenames, requirements, users, or business behavior;
- never use provider or connection configuration as prompt context.

The reviewer pass validates evidence, removes unsupported findings, and returns the final JSON contract. The UI should receive completed JSON rather than parse partially streamed JSON.

### 4.5 Refinement Findings acceptance criteria

- Analysis returns zero to five findings.
- Every finding matches the required schema.
- Every finding contains at least one valid evidence reference.
- Comment evidence retains its comment ID.
- Source evidence contains a selected source ID and indexed path.
- Unresolved decisions become clarifying questions, not invented acceptance criteria.
- Screenshot evidence is available to both analysis passes.
- Ticket-only and ticket-plus-code grounding are visibly distinguished.
- The same unchanged context produces substantially similar highest-impact findings.
- The explicit empty state is shown when the final findings array is empty.

## 5. Cross-feature integration

Source-file evidence in a refinement finding should open the matching path in Relevant Files when that path is present in the current retrieval results.

For the MVP:

- clicking evidence switches to Relevant Files;
- the matching file expands and is visually highlighted;
- if the file is not in the bounded Relevant Files result, the UI remains on the finding and explains that the excerpt is not currently displayed;
- no provider-specific deep link is required.

Both features must honor the same ticket source selection shown in the existing source-context bar.

## 6. Removal of Test Cases

Relevant Files replaces Test Cases rather than adding another tab.

After Relevant Files passes review, remove:

- the frontend Test Cases tab, components, models, parser, and AI service method;
- the Java test-case controller route and `AiCore` operation;
- the test-case system prompt and grounding constants;
- tests that exist only for test-case generation;
- UI wording that claims selected sources ground test generation.

Because the project has no production users, no compatibility endpoint or data migration is required.

## 7. Delivery phases and review gates

### Phase 1: Relevant Files backend (implemented)

- Define public DTOs.
- Add the authenticated ticket-scoped endpoint to existing workspace routes.
- Reuse internal retrieval and aggregate chunks into unique files.
- Add authorization, grouping, limits, warnings, empty-state, and service-failure tests.

**Review gate:** inspect the API response for a public GitHub ticket with one selected ready repository.

### Phase 2: Relevant Files frontend (implemented)

- Replace the Test Cases tab with Relevant Files while temporarily leaving unused backend test-case code in place.
- Add the list, expandable excerpt viewer, refresh action, and all empty/error states.
- Add component and service tests.

**Review gate:** verify paths and excerpts are useful for several tickets and remain scoped to the selected sources.

### Phase 3: Test Cases cleanup (implemented)

- Remove obsolete frontend and backend Test Cases code.
- Update source-context copy and architecture documentation.
- Run backend and frontend regression suites.

**Review gate:** confirm no Test Cases route, tab, prompt, parser, model, or dead component remains.

### Phase 4: Refinement Findings backend (implemented; awaiting review)

- Define the atomic findings contract.
- Replace the existing refinement prompts and parser shape.
- Retain the two-pass conservative reviewer.
- Return completed structured JSON.
- Add schema, evidence, cap, empty-state, image-context, and grounding tests.

**Review gate:** inspect raw findings for ticket-only and ticket-plus-code examples before building cards.

### Phase 5: Refinement Findings frontend (implemented; awaiting review)

- Rename the tab.
- Replace grouped sections with finding cards.
- Add evidence presentation, grounding label, copy action, loading/error behavior, and empty state.
- Add parser and component tests.

**Review gate:** manually run ticket-only, comment-grounded, screenshot-grounded, and code-grounded analyses.

### Phase 6: Integration and demo

- Link source evidence to Relevant Files.
- Run the public-repository demo.
- Verify provider-neutral labels and selected-source boundaries.
- Update architecture and MVP documentation.

**Review gate:** complete an end-to-end demo from ticket import through source selection, relevant-file inspection, and refinement findings.

## 8. Deferred scope

The following are intentionally outside this MVP:

- complete-file reconstruction;
- route/service/model/test dependency graphs;
- `DIRECT` versus `INFERRED` relationship labels;
- IDE integrations;
- sending scope maps to coding agents;
- Accept/Edit/Defer/Dismiss persistence;
- automatically modifying GitHub issues;
- finding history and semantic matching across runs;
- Pending Verification, Verified, and Stale lifecycle states;
- numerical AI confidence;
- generated Test Cases.

These capabilities should be reconsidered only after the demo validates retrieval relevance and finding quality.

## 9. Test strategy

### Java API

- workspace authorization and ticket ownership boundaries;
- selected-source filtering;
- unique-file grouping and bounded response sizes;
- graceful Python-service failure;
- findings schema and evidence validation;
- zero-finding behavior;
- image and comment provenance preservation;
- removal of Test Cases routes.

### Python intelligence service

- existing retrieval contract regression tests;
- no new work is expected unless Java aggregation exposes a missing field;
- exact-file retrieval is not part of this milestone.

### Angular frontend

- tab replacement and navigation;
- safe code-excerpt rendering;
- loading, empty, and error states;
- finding-card rendering and copy behavior;
- evidence-to-file navigation;
- removal of Test Cases code and parser paths.

### Manual demo

Use a public GitHub issue and repository with:

- a ticket description and comments;
- at least one screenshot;
- one selected indexed repository;
- several clearly related and unrelated files;
- at least one supported refinement gap.

Confirm that unrelated files are absent, evidence is inspectable, screenshots influence findings, and Backlogr returns no filler finding when the ticket is sufficiently specified.

## 10. Completion definition

This milestone is complete when:

1. Relevant Files has replaced Test Cases.
2. Refinement Findings has replaced Refinement Analysis.
3. Both features use only the ticket's explicit context selection.
4. Source evidence can be inspected without exposing provider credentials or internal service details.
5. The old Test Cases implementation has been removed.
6. The public demo and automated regression suites pass.
