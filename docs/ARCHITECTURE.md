# Backlogr Architecture

> Canonical architecture reference for the Backlogr product.
>
> Last reviewed: 2026-07-19

## 1. Purpose

Backlogr is a workspace for importing work items, reviewing their source context, and generating AI-assisted summaries, refinement analysis, and test cases.

The product is split across three repositories:

| Service | Repository | Primary responsibility |
|---|---|---|
| Web application | `C:\Users\jimmy\WebstormProjects\Backlogr` | Angular user interface and browser-side session/stream handling |
| Application API | `C:\Users\jimmy\IdeaProjects\BacklogrAPI\backlogr-API` | Authentication, workspaces, provider connections, tickets, source metadata, and ticket AI |
| Code intelligence | `C:\Users\jimmy\PycharmProjects\Code-themed` | Repository profiling, source-code indexing, and semantic code retrieval |

This document describes both the architecture that is operational today and the intended integration with the code-intelligence service. Where they differ, the current behavior is authoritative.

## 2. System context

```mermaid
flowchart LR
    User["Backlogr user"] --> Web["Angular web application"]
    Web -->|"JSON + JWT; SSE for AI"| API["Quarkus application API"]

    API --> AppDB["Application database<br/>SQLite dev/test; PostgreSQL production"]
    API --> GitHub["GitHub App API + webhooks"]
    API --> Jira["Atlassian Jira API"]
    API --> Azure["Azure DevOps API"]
    API --> TicketLLM["Gemini or Ollama"]

    API -. "planned internal integration" .-> Code["FastAPI code-intelligence service"]
    Code --> AzureCode["Azure DevOps Git API"]
    Code --> Redis["Redis cache"]
    Code --> Chroma["Chroma vector store"]
    Code --> CodeDB["Code-service SQLite database"]
    Code --> Voyage["Voyage AI embeddings"]
    Code --> ProfileLLM["Gemini or Ollama"]
```

### Current runtime boundary

The browser calls only the Quarkus API. The Quarkus API contains GitHub App authorization and lifecycle support and calls Jira, Azure DevOps, Gemini, and Ollama directly. Live GitHub operation requires a registered App and deployment credentials. It does **not** currently call the Python code-intelligence service.

The Python service is independently runnable and exposes repository-analysis APIs, but neither the Angular application nor the Java API consumes those APIs yet.

## 3. Service responsibilities

### 3.1 Angular web application

**Stack:** Angular 21, TypeScript 5.9, RxJS 7, plain CSS, `marked` for Markdown rendering.

The web application owns:

- Login, registration, logout, and session restoration UX.
- Workspace, membership, connection, and ticket screens.
- Ticket import and ticket-detail presentation.
- Starting and rendering streamed AI operations.
- Browser routing, transient UI state, and error presentation.

The web application does not own durable business data. It obtains data from the application API under `/api/v1`.

Authentication behavior:

- The access JWT is held in an Angular signal and sent as a Bearer token.
- The refresh token is stored in browser `localStorage`.
- Application startup attempts a refresh when a refresh token exists.
- The HTTP interceptor retries ordinary API requests after a `401`.
- SSE endpoints use `fetch()` and `ReadableStream`, because browser `EventSource` cannot attach the Authorization header.

Runtime API targets:

- Development: `http://localhost:8080`
- Production: `https://backlograpi-production.up.railway.app`

The Angular development proxy currently maps `/api` to port `8000`, but active client services construct absolute URLs using the environment API base. The proxy is therefore bypassed in the current implementation and should not be treated as the live routing configuration.

### 3.2 Quarkus application API

**Stack:** Java 21, Quarkus, Jakarta REST, Mutiny, Hibernate ORM/Panache, Flyway, MapStruct, SmallRye JWT.

This service is the product's public backend and current system of record. It owns:

- User accounts and password verification.
- JWT access tokens and refresh-token lifecycle.
- Workspaces, owners, and workspace memberships.
- Provider-neutral connections and external account targets.
- Imported-ticket metadata.
- Provider-neutral Sources associated with a workspace, including code repositories and future design resources.
- Authorization checks at workspace boundaries.
- Live retrieval of Jira ticket details and comments.
- Ticket TL;DR, refinement analysis, and test-case generation.

The internal organization is bounded-context first. Each business capability owns
its HTTP entry points, use cases, domain model, persistence, and provider adapters:

```mermaid
flowchart TB
    Accounts["accounts"] --> Workspaces["workspaces"]
    Onboarding["onboarding"] --> Accounts
    Onboarding --> Workspaces
    Sources["sources"] --> Connections["connections"]
    Tickets["tickets"] --> Connections
    Intelligence["intelligence"] --> Tickets
    Shared["common infrastructure"] -.-> Accounts
    Shared -.-> Workspaces
    Shared -.-> Connections
    Shared -.-> Sources
    Shared -.-> Tickets
    Shared -.-> Intelligence
```

Within a context, controllers remain thin, business rules live in `core`,
persistence belongs in `repository`, and external implementations belong in
`providers`. Business concepts must remain in their owning context rather than
being moved into `common`.

#### Public API groups

| Base path | Responsibility |
|---|---|
| `/api/v1/auth` | Login, refresh, logout, and external OAuth callbacks |
| `/api/v1/users` | Registration, current user, and user workspaces |
| `/api/v1/workspaces` | Workspaces, members, ticket import, and ticket retrieval |
| `/api/v1/providers` | Configured provider availability and capabilities |
| `/api/v1/connections` | Provider-neutral connections, authorization, testing, and connection targets |
| `/api/v1/webhooks/{provider}` | Signed provider lifecycle events |
| `/api/v1/workspaces/{workspaceId}/sources` | Provider-neutral workspace Sources |
| `/api/v1/workspaces/{workspaceId}/ai` | Streaming ticket insights |

#### Ticket behavior

An imported ticket record stores identity and workspace association, rather than a complete durable copy of the external issue. When a ticket is opened or used for AI:

1. The API verifies workspace membership.
2. It resolves the imported ticket and its provider.
3. It resolves or refreshes the user's provider credentials.
4. It fetches current ticket content and comments from the provider.
5. It maps the provider response into Backlogr DTOs.

Jira is the currently implemented ticket-import provider. GitHub and Azure DevOps can supply repository Sources; the Source model also supports non-code resource types such as future Figma design files.

#### Ticket AI behavior

The Java API currently performs ticket AI internally:

- `GET .../tldr` streams a concise summary.
- `GET .../refinement` performs a non-streamed first pass followed by a streamed reviewer pass.
- `GET .../test-cases` streams categorized test cases.

Ticket title, description, and comments form the prompt context. Connected source code and repository profiles are not yet included.

The AI factory supports Gemini and Ollama adapters. Current `AiCore` selection is hard-coded to Gemini; configuration alone does not switch the provider.

### 3.3 FastAPI code-intelligence service

**Stack:** Python, FastAPI, Pydantic, SQLAlchemy async, Azure DevOps SDK, Redis, Chroma, Voyage AI, Gemini, and Ollama.

This service is intended to supply repository-level context for ticket AI. It owns:

- Reading repository trees and file contents from Azure DevOps.
- Generating a structured repository description/profile.
- Splitting source files into chunks.
- Creating source-code embeddings with Voyage AI.
- Persisting embeddings and chunks in Chroma.
- Caching file contents, chunks, and embeddings in Redis.
- Performing semantic retrieval for natural-language prompts.
- Persisting basic project/profile information in its own database.

#### Current endpoints

| Endpoint | Behavior |
|---|---|
| `POST /api/v1/describe-project` | Uses an LLM tool loop to explore a repository and persist a structured project description |
| `POST /api/v1/analyze-project` | Reads, chunks, embeds, and indexes the repository |
| `POST /api/v1/find-relevant-code` | Embeds a prompt and returns nearest indexed code chunks |

The service presently accepts the Azure DevOps token and repository coordinates in request bodies. It has permissive CORS and no Backlogr JWT validation. It should therefore be treated as a trusted internal service, not as a browser-facing public API.

## 4. Data ownership

| Data | Owner | Storage | Notes |
|---|---|---|---|
| Users and password hashes | Quarkus API | Application DB | Passwords are BCrypt hashes |
| Refresh tokens | Quarkus API | Application DB | Access JWTs are signed and not persisted |
| Provider credentials | Quarkus API | Application DB | Used for Jira/Azure calls |
| Workspaces and memberships | Quarkus API | Application DB | Primary authorization boundary |
| Imported-ticket identity | Quarkus API | Application DB | Full issue content is fetched live |
| Connected repository metadata | Quarkus API | Application DB | Workspace-scoped; profiling not yet orchestrated |
| Project descriptions | Python service | Code-service DB | Not currently linked to a Backlogr workspace record |
| File/chunk cache | Python service | Redis | Operational cache, not source of truth |
| Source chunks and embeddings | Python service | Chroma | Currently a shared collection |
| Jira work-item content | Jira | External source of truth | Read-only from Backlogr |
| Repository contents | Azure DevOps | External source of truth | Read-only from Backlogr |

## 5. Important request flows

### 5.1 Login and authenticated API request

```mermaid
sequenceDiagram
    actor User
    participant Web as Angular
    participant API as Quarkus API
    participant DB as Application DB

    User->>Web: Submit email and password
    Web->>API: POST /api/v1/auth/login
    API->>DB: Verify user and BCrypt hash
    API-->>Web: Access JWT + refresh token
    Web->>API: Request with Bearer JWT
    API->>API: Read user ID from JWT subject
    API-->>Web: Authorized response
```

### 5.2 Connect a GitHub App installation

```mermaid
sequenceDiagram
    actor User
    participant Web as Angular
    participant API as Quarkus API
    participant GitHub as GitHub
    participant DB as Application DB

    User->>Web: Connect GitHub
    Web->>API: POST /api/v1/connections/authorization
    API->>DB: Store signed, expiring, one-time state
    API-->>Web: GitHub installation URL
    Web->>GitHub: Open installation popup
    GitHub->>API: OAuth callback with code, state, and installation
    API->>GitHub: Verify installation belongs to authorizing user
    API->>DB: Upsert provider-neutral connection and target
    API-->>Web: Redirect popup to public frontend callback
    Web->>Web: postMessage result to onboarding and close popup
    Web->>API: Reload server-backed onboarding state
```

The callback page is intentionally outside authenticated Angular routes. It does not receive credentials or durable connection data; it only reports success or failure to the same-origin opener. The API validates the signed state and installation ownership before redirecting. `FRONTEND_URL` controls the trusted frontend origin used for this redirect.

### 5.3 Import and view a Jira ticket

```mermaid
sequenceDiagram
    participant Web as Angular
    participant API as Quarkus API
    participant DB as Application DB
    participant Jira as Jira API

    Web->>API: Import Jira ticket URL
    API->>DB: Verify membership and connection
    API->>Jira: Fetch issue with user credentials
    API->>DB: Store ticket identity and workspace link
    API-->>Web: Ticket response
    Web->>API: Open imported ticket
    API->>Jira: Fetch current issue and comments
    API-->>Web: Current ticket aggregate
```

### 5.4 Generate ticket insight today

```mermaid
sequenceDiagram
    participant Web as Angular
    participant API as Quarkus API
    participant Jira as Jira API
    participant LLM as Gemini/Ollama

    Web->>API: GET AI endpoint with JWT
    API->>Jira: Fetch current ticket and comments
    API->>LLM: Prompt with ticket context
    LLM-->>API: Generated tokens
    API-->>Web: SSE token stream
```

### 5.5 Intended code-grounded insight

This flow is architectural intent and is not implemented end to end:

```mermaid
sequenceDiagram
    participant API as Quarkus API
    participant Code as Code-intelligence service
    participant Azure as Azure DevOps
    participant Vector as Chroma/Voyage
    participant LLM as Ticket LLM

    API->>Code: Profile/index workspace repository
    Code->>Azure: Read repository contents
    Code->>Vector: Store source embeddings
    Code-->>API: Profile/index status
    API->>Code: Find code relevant to ticket
    Code->>Vector: Semantic search
    Code-->>API: Relevant source chunks + repository profile
    API->>LLM: Ticket, comments, profile, and relevant code
    LLM-->>API: Grounded ticket insight
```

## 6. Integration contract still required

Before connecting the Java and Python services, define a backend-to-backend contract covering:

- Service authentication and authorization.
- Stable external Source identity shared with the Java `sources` record.
- Workspace and tenant isolation.
- Profile/index lifecycle states such as queued, profiling, indexed, failed, and stale.
- Asynchronous execution for repository indexing.
- Re-index triggers based on branch or commit identity.
- Timeouts, retry policy, idempotency, and failure reporting.
- Retrieval requests scoped by workspace, repository, and optionally branch/commit.
- Limits on returned code and protection against secrets entering model prompts.
- Ownership and deletion behavior for Redis, Chroma, and project-profile data.

The browser should continue to call only the Quarkus API. Provider credentials should be resolved by the Java service and sent to the Python service only across a protected internal boundary, or replaced with a narrower delegated credential mechanism.

## 7. Known architectural gaps and risks

1. **The Java-to-Python boundary is absent.** Repository metadata can be registered, but no profiling or semantic-retrieval orchestration exists in the Java API.
2. **Python data is not tenant-scoped.** Chroma uses a shared collection, while cache keys and chunk IDs are not consistently qualified by workspace and repository. Identical paths across repositories can collide.
3. **The Python API is not secured.** It accepts provider tokens directly and allows every CORS origin.
4. **Repository jobs are synchronous.** Large repository analysis can take minutes and should become an observable background job before production use.
5. **AI provider selection is partially hard-coded.** The Java service has a provider abstraction but selects Gemini directly in `AiCore`.
6. **Application CORS reflects arbitrary origins while allowing credentials.** Production should use an explicit origin allowlist.
7. **Frontend documentation has drifted.** Some contracts describe the original mock-only application and should not override the implemented `/api/v1/workspaces/...` APIs.
8. **The Python test harness has drifted.** `test_describe.py` references earlier method and constructor names and is not a reliable automated suite in its current form.

## 8. Environment and local development

### Web application

```text
cd C:\Users\jimmy\WebstormProjects\Backlogr
npm install
npm start
```

Default browser URL: `http://localhost:4200`

### Application API

```text
cd C:\Users\jimmy\IdeaProjects\BacklogrAPI\backlogr-API
.\gradlew.bat quarkusDev
```

Default API URL: `http://localhost:8080`

Development and test use SQLite. Production expects PostgreSQL configuration through `DB_URL`, `DB_USER`, and `DB_PASSWORD`.

GitHub App authorization additionally requires the App ID, slug, OAuth client credentials, private key, webhook secret, and authorization-state secret. `FRONTEND_URL` is `http://localhost:4200/` in development and must be the deployed Angular origin in production.

Important integrations are configured with Jira OAuth values, Azure DevOps user tokens, Gemini credentials, or Ollama URL/model values. Secrets must stay in environment variables or secret management and must not be committed.

### Code-intelligence service

```text
cd C:\Users\jimmy\PycharmProjects\Code-themed
uvicorn main:app --reload --port 8000
```

It additionally expects the infrastructure and credentials required for Redis, Chroma persistence, Voyage AI, Azure DevOps, and the selected LLM provider.

## 9. Architectural rules

Use these rules when extending the system:

1. The Quarkus API remains the sole public backend used by the browser.
2. Workspace membership is the primary authorization boundary and must be checked before accessing tickets, repositories, profiles, or retrieved code.
3. External provider credentials remain owned by the application API and must never be returned to the browser after connection.
4. The Python service owns code profiling and retrieval mechanics; the Java service owns product authorization and workflow orchestration.
5. External work items and repositories remain read-only sources of truth unless a separate write capability is explicitly designed.
6. Long-running indexing is modeled as an asynchronous, idempotent job with visible status.
7. Every cache entry, vector document, and project record must be scoped by stable workspace and repository identifiers.
8. AI output is untrusted generated content. Validate structured output and sanitize rendered HTML/Markdown.
9. New API contracts should be documented here when they alter service ownership or cross-service data flow.

## 10. Document authority and maintenance

This file is the canonical cross-repository architecture reference. Service-level README files remain useful for build and implementation details, but this document takes precedence for service boundaries, data ownership, and integration direction.

Update this document whenever any of the following changes:

- A bounded context is introduced, removed, or changes ownership.

- A responsibility moves between services.
- A new cross-service call or external dependency is introduced.
- Authentication, data ownership, or tenant isolation changes.
- The repository profiling/indexing workflow becomes operational.
- Deployment topology or production storage changes.
