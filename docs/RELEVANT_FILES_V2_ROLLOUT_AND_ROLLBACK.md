# Relevant Files v2 rollout and rollback

## Purpose

Relevant Files v2 makes discovery implementation-first, module-aware, and sensitive to
the ticket title, description, tags, and individual comments. It expands the v2 indexing
catalog using general file facts such as extension, module, test location, and fixture
location. It does not change the existing v1 analysis retrieval used by TL;DR or
Refinement Findings.

This is an MVP rollout. Its primary safety property is isolation: v2 can be tested and
disabled without deleting or rewriting the operational v1 index.

## Compatibility guarantees

- `/internal/v1/retrieve` and its request/response contract are unchanged.
- The legacy Chroma collection remains unchanged.
- `/internal/v2/files/retrieve` reads a separate v2 Chroma collection.
- Relevant Files uses v2 by default. There is no automatic fallback that could hide a
  v2 failure.
- Setting `RELEVANT_FILES_RETRIEVAL_VERSION=v1` makes only Relevant Files call the
  existing v1 retrieval endpoint.
- TL;DR and Refinement Findings continue using v1 throughout this rollout.
- v1 and v2 Relevant Files cache keys use different contract versions, so switching
  versions cannot serve a cached response produced by the other version.
- A v2 indexing failure is logged but does not mark a successfully built v1 index as
  failed.

## Configuration

Java API:

```text
RELEVANT_FILES_RETRIEVAL_VERSION=v2
```

Python service (optional overrides; the defaults are suitable for the MVP):

```text
# Optional; omit to derive <CHROMA_COLLECTION>-file-discovery-v2
CHROMA_FILE_DISCOVERY_COLLECTION=<legacy-collection-name>-file-discovery-v2
FILE_DISCOVERY_MAX_FILES=1000
FILE_DISCOVERY_SUPPORT_RATIO=0.15
FILE_DISCOVERY_MAX_FILE_CHARACTERS=50000
FILE_DISCOVERY_MAX_SOURCE_CHARACTERS=5000000
```

`CHROMA_FILE_DISCOVERY_COLLECTION` must not be the same value as the legacy
`CHROMA_COLLECTION`.

## Rollout order

1. Deploy the Python intelligence service. This adds the v2 endpoint and isolated v2
   collection while leaving v1 operational.
2. Re-index one demo Source. Re-indexing builds both the v1 index and its new v2 file
   catalog. Existing Sources must be re-indexed before v2 can return files.
3. Smoke-test the Python service's `/internal/v2/files/retrieve` endpoint for that Source.
4. Deploy the Java API with `RELEVANT_FILES_RETRIEVAL_VERSION=v2`.
5. Open Relevant Files in the UI and use refresh once to bypass any earlier result.
6. Re-index the remaining Sources only after the demo Source passes review.

The Angular response contract is unchanged, so the frontend does not require a
coordinated deployment for this rollout.

## MVP acceptance checks

Use tickets that cover these cases:

1. A comment names a file or unambiguous filename. That file appears first even if it is
   a test or fixture.
2. A normal application ticket returns mostly implementation files from the most
   relevant module. Tests and fixtures appear only as limited supporting context.
3. An automation or infrastructure ticket can rank executable or declarative files as
   primary instead of assuming every implementation is a conventional source class.
4. No more than ten files are returned, with no more than two excerpts per file.
5. Relevant Files links still open the indexed revision.
6. TL;DR and Refinement Findings still run successfully, confirming their v1 retrieval
   path was not changed.

## Rollback procedure

Use this procedure if v2 returns no files, poor rankings, malformed responses, or causes
the Relevant Files request to fail:

1. In the Java API Railway service, set:

   ```text
   RELEVANT_FILES_RETRIEVAL_VERSION=v1
   ```

2. Redeploy or restart only the Java API service.
3. Refresh Relevant Files and verify files are returned through the legacy behavior.
4. Verify TL;DR and Refinement Findings. They should be unaffected because they never
   switched to v2.

Do not delete either Chroma collection and do not re-index during rollback. The v1 index
is intentionally retained. A Python rollback is unnecessary unless the Python service
itself cannot run; the deployed Java switch is sufficient to keep Relevant Files
operational.

## Returning to v2

1. Fix and deploy the Python v2 implementation.
2. Re-index one demo Source to rebuild its isolated v2 catalog.
3. Test `/internal/v2/files/retrieve` directly.
4. Set `RELEVANT_FILES_RETRIEVAL_VERSION=v2` on the Java API and redeploy it.
5. Refresh Relevant Files in the UI, validate the acceptance checks, and then re-index
   other Sources as needed.

## Operational signals

- `V2 file discovery indexing failed without affecting V1` means the legacy index is
  ready but the Source must be re-indexed after the v2 problem is corrected.
- A v2 warning that the file-discovery catalog is missing means the Source was indexed
  before this rollout or its isolated v2 build failed.
- `file_discovery_rerank_failed` falls back to deterministic vector scoring inside v2;
  it does not call v1 automatically.
