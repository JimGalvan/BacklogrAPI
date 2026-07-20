# Milestone 2: Provider-Neutral Code-Grounded AI

> Status: in progress
>
> Target: post-MVP
>
> Depends on: Milestone 1 and stable workspace source records

## 1. Outcome

Backlogr can profile and index eligible workspace sources, retrieve source context relevant to a ticket, and use that context to generate code-grounded insights. GitHub repositories are the first active implementation, while provider-specific repository access remains behind adapters.

Grounding has two complementary layers: a stable, revision-scoped source profile and ticket-specific relevant-code excerpts. The source profile describes the repository's purpose, capabilities, stack, integrations, data/storage approach, and architecture. Relevant-code retrieval then selects concrete files and excerpts for the current ticket. TL;DR, refinement analysis, and test-case generation consume both layers with operation-specific prompt budgets.

Tickets remain workspace-level objects and are not constrained to one repository. Workspace sources are reusable, while each ticket explicitly selects zero or more workspace sources as its AI context. An empty selection means ticket-only analysis. The same selection grounds TL;DR, refinement analysis, and test-case generation without changing ticket ownership.

## 2. Architectural principles

1. The browser calls only the Quarkus API.
2. Quarkus remains the authorization boundary and owner of users, workspaces, connections, sources, and tickets.
3. The Python service is an internal code-intelligence worker, not a public integration API.
4. `sourceId` is the stable cross-service identity; provider repository IDs are attributes, not tenancy boundaries.
5. Provider credentials are short-lived, transmitted only over the protected internal boundary, and never persisted by Python.
6. Python repository access is adapter-based; analysis cores do not depend directly on Azure or GitHub SDK classes.
7. Every cache, vector, profile, job, and retrieval operation is scoped by workspace and source.
8. Indexing is asynchronous, idempotent, observable, and revision-aware.
9. Retrieved code is supporting context, not permission to invent requirements.

## 3. Current gaps

- The Java API does not call the Python service.
- Python controllers instantiate `AzureDevOpsService` directly.
- Python request DTOs require Azure token, project reference, repository ID, and base URL.
- No GitHub tree/file-content adapter exists.
- Chroma uses one shared collection without workspace/source filters.
- Redis file-content keys use only file paths.
- Vector IDs use only file paths and chunk indexes.
- Repository indexing runs synchronously inside HTTP requests.
- The Python API has permissive CORS and no service authentication.
- Source deletion does not delete profiles, chunks, embeddings, or caches.
- Java AI prompts do not include source profiles or retrieved code.
- The working repository-description flow demonstrated by `Code-themed/notebooks/describe_project.ipynb` is Azure-shaped and keyed by `repo_id`, so its useful profiling behavior is not yet exposed through the provider-neutral source identity.

## 4. Target system flow

```mermaid
sequenceDiagram
    participant API as Quarkus API
    participant Code as Code intelligence
    participant GitHub as GitHub API
    participant Vector as Chroma/Voyage
    participant LLM as Ticket LLM

    API->>Code: Create indexing job(workspaceId, sourceId, provider, locator, revision, credential)
    Code-->>API: Accepted(jobId)
    Code->>GitHub: List tree and read allowed files
    Code->>Vector: Store source-scoped chunks and embeddings
    Code-->>API: Job status: indexed

    API->>Code: Retrieve(query, workspaceId, sourceIds, limits)
    Code->>Vector: Filtered semantic search
    Vector-->>Code: Relevant source chunks
    Code-->>API: Profile, chunks, paths, revision
    API->>LLM: Ticket + comments + source profile + relevant code
    LLM-->>API: Grounded insight with source references
```

## 5. Internal contracts

Exact schemas should be finalized before implementation. The following fields define the minimum semantic contract.

### 5.1 Start or refresh indexing

```json
{
  "workspaceId": "uuid",
  "sourceId": "uuid",
  "provider": "GITHUB",
  "sourceType": "REPOSITORY",
  "locator": {
    "externalSourceId": "provider repository id",
    "organization": "owner",
    "projectReference": null,
    "name": "repository",
    "defaultBranch": "main"
  },
  "revision": "branch head commit sha",
  "credential": {
    "scheme": "BEARER",
    "value": "short-lived installation token",
    "expiresAt": "instant"
  }
}
```

The credential is request-scoped and must be redacted from logs, excluded from job payload persistence, and discarded after provider reads finish.

### 5.2 Indexing job response

```json
{
  "jobId": "uuid",
  "workspaceId": "uuid",
  "sourceId": "uuid",
  "status": "INDEXING",
  "revision": "commit sha"
}
```

Allowed lifecycle states:

- `INDEXING`
- `READY`
- `FAILED`

These values are the shared Java/Python internal contract. Quarkus maps them to the
public Source lifecycle (`PROFILING`, `PROFILED`, or `FAILED`) rather than exposing
provider-service implementation states directly.

### 5.3 Relevant-code retrieval

```json
{
  "workspaceId": "uuid",
  "sourceIds": ["uuid"],
  "query": "normalized ticket intent",
  "maxChunks": 8,
  "maxCharacters": 24000
}
```

Every response chunk should include:

- `sourceId`
- Provider.
- Repository name.
- Revision.
- Path.
- Start/end line when available.
- Text.
- Relevance score.

The service must reject a source that does not belong to the supplied workspace.

### 5.4 Source profile

Repository indexing must produce and persist a structured profile for the exact indexed revision. The initial profile contract preserves the behavior demonstrated by `Code-themed/notebooks/describe_project.ipynb` and its `DescribeCore` tool loop:

```json
{
  "workspaceId": "uuid",
  "sourceId": "uuid",
  "revision": "commit sha",
  "type": "Web API",
  "purpose": "What the repository does and who it serves.",
  "capabilities": ["Key repository capability"],
  "stack": "Primary languages and frameworks",
  "integrations": ["External service or API"],
  "data": "How data is stored and managed",
  "architecture": "High-level architectural structure"
}
```

The profiler should continue to inspect the repository selectively through directory-listing and file-reading tools rather than loading the entire source. It must read through `RepositoryContentProvider`, persist by Backlogr `sourceId` and revision instead of provider `repo_id`, and run once per indexed revision rather than once per ticket analysis.

Grounded retrieval responses include the stored profile together with relevant code excerpts. The profile supplies repository-level context; excerpts supply ticket-specific evidence. A missing profile must be represented explicitly and must not be replaced with invented repository assumptions.

## 6. Provider adapter boundary in Python

Introduce a small repository-content capability instead of making the analysis cores aware of GitHub or Azure SDKs:

```text
RepositoryContentProvider
  supports(provider, sourceType)
  resolve_revision(locator, credential)
  list_files(locator, revision, credential)
  read_file(locator, revision, path, credential)
```

Initial adapters:

- `GitHubRepositoryContentProvider` — active.
- `AzureDevOpsRepositoryContentProvider` — retained but dormant until Azure connection work resumes.

Figma and other non-code sources do not implement this repository capability. Future source-type-specific profilers can use separate capabilities without forcing repository concepts onto every source.

## 7. Tenant-safe storage model

### 7.1 Project/profile database

Replace globally unique `repo_id` identity with a record keyed by Backlogr `sourceId`, including:

- Workspace ID.
- Source ID.
- Provider.
- External source ID.
- Source type.
- Indexed revision.
- Profile version.
- Index status and failure summary.
- Indexed and last-requested timestamps.

No historical backfill is required during development. The Python database and local vector/cache stores may be recreated when the new schema is introduced.

### 7.2 Chroma

Every chunk ID must be qualified by source and revision, for example:

```text
{sourceId}:{revision}:{pathHash}:{chunkIndex}
```

Every chunk must carry metadata for workspace ID, source ID, provider, revision, path, and language. Retrieval must filter by workspace and allowed source IDs.

### 7.3 Redis

Cache keys must include source and revision:

```text
source:{sourceId}:revision:{revision}:file:{pathHash}
source:{sourceId}:revision:{revision}:chunk:{contentHash}
```

Source deletion and revision replacement require bounded cleanup operations.

## 8. Content safety and indexing policy

- Index text files from an explicit allowlist of useful extensions and known configuration filenames.
- Apply per-file and per-source size limits.
- Skip binaries, generated output, dependency folders, vendored code, lockfile bodies, and probable secrets.
- Respect the selected/default branch and record the exact commit SHA.
- Never log raw credentials, full file contents, or complete prompts.
- Limit retrieved characters before adding code to an LLM prompt.
- Treat repository content as untrusted input and guard against prompt injection in source files.

## 9. Proposed implementation tickets

### M2.1 — Finalize the Java-to-Python internal contract

Define schemas, service authentication, timeouts, idempotency keys, error mapping, and credential redaction. Add contract tests owned by both services.

### M2.2 — Refactor Python repository access behind capabilities

Extract `RepositoryContentProvider`, move Azure behavior into its adapter, and remove Azure types from controllers and core constructors.

### M2.3 — Add the GitHub repository adapter

Use the installation token supplied by Quarkus to resolve the branch revision, list the repository tree, and read allowed file contents. Do not persist the token.

### M2.4 — Introduce source-scoped indexing storage

Update the Python database, Redis keys, Chroma IDs, metadata, filtered queries, and deletion lifecycle. Persist the structured repository profile by workspace, source, and indexed revision. Development data may be reset; no backfill is required.

### M2.5 — Make indexing asynchronous and observable

Return a job immediately, expose job/source status, retry transient provider failures, and make repeated requests for the same source/revision idempotent.

### M2.6 — Orchestrate indexing from Quarkus

When an eligible repository source is added or refreshed, resolve a short-lived provider credential and create an indexing job. Persist normalized indexing status against the source or a dedicated source-intelligence record.

### M2.7 — Add ticket-selected, workspace-scoped relevant-code retrieval

Persist the ticket-to-source context selection, build retrieval queries from normalized ticket intent, search only the selected ready sources after validating workspace ownership, enforce limits, and return each source's revision-scoped profile together with relevant source/path references. Empty selection falls back to ticket-only analysis.

### M2.8 — Ground ticket AI with source context

Add source profile and relevant code sections to TL;DR, refinement-analysis, and test-case prompts. Use operation-specific retrieval queries and context limits while sharing one grounding pipeline. Clearly distinguish ticket facts, repository-level profile context, and relevant-code evidence, and include source/path references in generated output where supported by the UI contract.

### M2.9 — Secure and operate the internal service

Remove browser-oriented permissive CORS, authenticate Quarkus requests, define health/readiness checks, redact secrets, add metrics, and document deployment/network requirements.

### M2.10 — Add end-to-end and isolation coverage

Test GitHub indexing, re-indexing, retrieval, deletion, expired credentials, multiple workspaces, multiple repositories with identical paths, and prompt-size limits without live provider/model dependencies.

## 10. Acceptance criteria

- Adding a GitHub repository creates an observable indexing job.
- The indexed revision is a specific commit, not only a mutable branch name.
- A GitHub App token is never stored or logged by Python.
- Two workspaces with identical paths cannot see or overwrite each other's chunks.
- Retrieval never returns chunks outside the authorized workspace/source set.
- A ticket can use context from multiple workspace repository sources without being owned by one source.
- Every ready repository source has a structured profile tied to its indexed revision.
- TL;DR, refinement analysis, and test-case generation can consume both the source profile and ticket-relevant code excerpts.
- Source deletion removes or tombstones its profile, vectors, and caches.
- AI output identifies when no indexed source context is available.
- AI output does not claim that unreturned files were inspected.
- Jira, Figma, and Azure remain optional providers; GitHub is the only required active repository adapter for the first release.

## 11. Non-goals

- Constraining ticket ownership to a repository.
- Direct browser calls to Python.
- Persisting long-lived provider credentials in Python.
- Indexing every source type through repository abstractions.
- Real-time indexing on every commit for the first release.
- Full code generation or autonomous code changes.
- Cross-workspace or organization-wide semantic search.

## 12. Rollout

1. Develop against disposable Python DB, Redis, and Chroma data.
2. Validate one small public GitHub demo repository.
3. Validate two repositories containing identical file paths to prove isolation.
4. Enable indexing only for explicit development workspaces.
5. Add visible failure/retry status before expanding access.
6. Run the complete onboarding-to-grounded-insight demo.

## 13. Decisions to confirm before implementation

Recommended defaults are recorded so planning can proceed, but these product/deployment decisions should be confirmed:

1. **Index trigger:** automatically enqueue indexing after a repository source is added. Recommended: yes.
2. **Multiple-source retrieval:** search only the ready workspace sources explicitly selected for the ticket; selecting none means ticket-only analysis. Confirmed for the MVP.
3. **Initial internal authentication:** use a rotated service credential over a private network for the first deployment, with a stronger workload-identity mechanism later. Recommended: acceptable for MVP infrastructure.
4. **Refresh trigger:** provide manual refresh first and add webhook/commit-driven refresh later. Recommended: yes.

See [MILESTONE_1_GITHUB_ISSUE_AI.md](MILESTONE_1_GITHUB_ISSUE_AI.md) and [ARCHITECTURE.md](ARCHITECTURE.md).
