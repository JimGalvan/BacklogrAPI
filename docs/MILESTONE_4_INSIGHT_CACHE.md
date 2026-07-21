# Milestone 4: Redis Insight Cache

> Status: MVP implementation complete — awaiting end-to-end review
>
> Target: demo MVP

## Outcome

Backlogr will reuse the code-intelligence Redis instance to cache the completed content shown in
ticket insight tabs. The Java API owns these cache entries; the Python service continues to own
indexing, file-content, chunk, and embedding keys.

The cache reduces repeated AI and retrieval work without becoming a source of truth. An unavailable
cache must never prevent a tab from generating normally.

## MVP principles

- Use the existing Redis instance with a separate `backlogr:insight:` key namespace.
- Store only validated public responses, never credentials, raw provider responses, or partial streams.
- Hash input context rather than placing ticket or source content in Redis keys.
- Treat Redis reads and writes as fail-open performance optimizations.
- Do not cache failures, authorization errors, malformed model responses, or incomplete TL;DR output.
- Let explicit **Re-analyze** and **Refresh relevance** actions bypass and replace cached values.
- Keep a configurable 24-hour TTL; content fingerprints provide correctness, while TTL cleans up old keys.
- Defer distributed locks, stale-while-revalidate, cache administration screens, and user-facing cache badges.

## Key and fingerprint

Keys use this shape:

```text
backlogr:insight:v1:{workspaceId}:{ticketId}:{operation}:{sha256-fingerprint}
```

The fingerprint includes the inputs that can change the result:

- canonical ticket title, description, priority, tags, comments, and comment metadata;
- image URLs, labels, origin, and comment provenance supplied to multimodal prompts;
- selected source IDs, states, indexed revisions, profiles, and retrieved excerpts;
- operation-specific retrieval limits;
- system prompt or output-contract version;
- configured AI provider and model for generated content.

The cache key contains only identifiers and the hash. It does not contain ticket text, filenames,
comments, provider credentials, or prompts.

## Cached responses

| Operation | Cached value | Initial behavior |
|---|---|---|
| Refinement Findings | validated `RefinementFindingsResponse` | First implementation; avoids both model calls on a hit |
| Relevant Files | sanitized `RelevantFilesResponse` | Later; avoids repeat query embedding and vector retrieval |
| TL;DR | completed and validated tagged response | Later; misses continue streaming and cache only on completion |

Empty successful responses may be cached. Failed responses must not be cached.

## Redis ownership and configuration

The Java API connects directly to the same Redis deployment used by Code-themed. It does not call
the Python service to read or write cached insight results.

Recommended configuration:

```properties
INSIGHT_CACHE_ENABLED=true
REDIS_URL=redis://localhost:6379
INSIGHT_CACHE_TTL_SECONDS=86400
```

Local Docker exposes the existing Python Redis container on `localhost:6379`. In Railway, both
services receive the same private Redis URL. Existing Python keys (`source:`, `chunks:`, `emb:`, and
`qemb:`) remain unchanged.

Redis health does not determine Java API readiness because insight caching is optional. Every cache
exception is logged without the cached value or input content and then treated as a miss.

## Delivery phases

### Phase 1: Cache foundation and Refinement Findings

- Add the Quarkus Redis client and named insight-cache connection.
- Add cache key/fingerprint and fail-open value storage.
- Cache only the validated final refinement response.
- Add `refresh=true` bypass from the frontend's repeated analysis action.
- Test hit, miss, bypass, content change, TTL write, and Redis failure behavior.

**Review gate:** repeat one refinement request and confirm the second request makes no model calls;
then use Re-analyze and confirm it replaces the cached response.

### Phase 2: Relevant Files

- Include every selected source state and indexed revision in the pre-retrieval fingerprint.
- Cache the sanitized relevant-files response.
- Give **Refresh relevance** explicit bypass semantics.
- Use a short-lived entry for indexing states or rely on the status-bearing fingerprint.

**Review gate:** verify selection changes and successful reindexing produce immediate misses.

### Phase 3: TL;DR

- Serve hits through the existing SSE contract.
- Accumulate a miss while streaming to the browser.
- Validate and write only after successful completion.
- Ensure cancellation or malformed output produces no entry.

**Review gate:** confirm cached output preserves comment links and cancelled streams are not cached.

### Phase 4: Python retrieval optimization and documentation

- Reuse Redis for query embeddings in the current source-retrieval path.
- Keep query-embedding keys model- and content-qualified.
- Document local and Railway shared-Redis configuration and useful cache logs.

Implemented with `qemb:voyage-code-2:{sha256-query}` keys in the active source-retrieval
path. Redis read/write failures are logged and treated as cache misses.

## Observability

Emit structured events for `hit`, `miss`, `bypass`, `write`, `read_failure`, and `write_failure` with:

- operation;
- workspace and ticket identifiers;
- a short fingerprint prefix;
- elapsed time where useful.

Never log the cached response, raw prompt, ticket text, source excerpts, or credentials.

## Deferred scope

- distributed request coalescing or Redis locks;
- stale response fallback when providers are unavailable;
- manual cache deletion UI;
- cross-operation retrieval-result sharing;
- cache hit badges in the product;
- long-term insight history or persistence in PostgreSQL.
