# Backlogr

**AI-assisted backlog refinement grounded in tickets, screenshots, comments, and source code.**

Backlogr helps development teams discover missing requirements, ambiguous behavior, edge
cases, and likely implementation impact before work begins. It turns a GitHub issue and
an indexed repository into concise summaries, structured refinement findings, and the
source files that support them.

Built for **OpenAI Build Week 2026** in the **Developer Tools** category.

**[Live demo](https://backlogrweb-production.up.railway.app/)** · **[Demo video](https://www.youtube.com/watch?v=I5hB2ElFFtA)** · **[Devpost submission](https://devpost.com/software/devtest)**

> Judges: use the hosted URL and credentials supplied in the private Devpost testing
> instructions. The prepared account contains imported Excalidraw tickets, an indexed
> Excalidraw repository, and an authorized GitHub connection.

## Repositories

Backlogr is built as three cooperating services:

| Repository | Purpose |
|---|---|
| [BacklogrWeb](https://github.com/JimGalvan/BacklogrWeb) | Angular web application and review interface |
| [BacklogrAPI](https://github.com/JimGalvan/BacklogrAPI) | Quarkus API, authentication, GitHub integration, and AI orchestration (this repository) |
| [Code-themed](https://github.com/JimGalvan/Code-themed) | FastAPI repository indexing and semantic code retrieval service |

## The problem

Software tickets often describe the desired outcome without capturing edge cases,
affected components, technical constraints, or testable acceptance criteria. Developers,
QA engineers, and product owners compensate by searching repositories and resolving
ambiguities during refinement—or after implementation has already started.

That late discovery creates rework, delays, and missed behavior. Backlogr moves the
investigation earlier by reviewing each ticket against its comments, screenshots, and
the code that is most relevant to the proposed change.

## How it works

1. Connect a GitHub account and select a repository.
2. Import a GitHub issue into a Backlogr workspace.
3. Backlogr profiles and indexes the repository.
4. Select the indexed Source as context for the ticket.
5. Backlogr retrieves the files and excerpts most relevant to that ticket.
6. GPT-5.6 analyzes the ticket, comments, screenshots, repository profile, and retrieved
   excerpts.
7. Review the TL;DR, structured refinement findings, their evidence, and the relevant
   files before updating the ticket.

## Current MVP features

### Indexed repository Sources

A GitHub repository can be added to a workspace as a reusable Source. Backlogr profiles
its purpose and architecture, indexes its files, and exposes indexing status so the team
knows when code-grounded analysis is ready.

### Ticket TL;DR

The TL;DR condenses the ticket, screenshots, comments, and selected code context into a
fast briefing. Grounding metadata makes it clear whether the result used ticket context
only or ticket and repository context.

### Refinement Findings

Backlogr produces zero to five atomic findings ordered by likely implementation impact.
Each finding includes a category, the specific gap, validated evidence, the decision the
team needs to make, the smallest useful ticket change, and a verification rule.

The fixed finding categories cover missing acceptance criteria, ambiguous behavior,
contradictions, edge cases, data or migration behavior, API compatibility, scope or
dependency gaps, and testability gaps.

### Relevant Files

Relevant Files shows the indexed files and excerpts retrieved for the current ticket.
Source-file evidence in a refinement finding can take the reviewer directly to the
matching excerpt, making code-related conclusions inspectable instead of opaque.

Its isolated v2 retrieval favors implementation files in the modules closest to the
ticket while keeping a small allowance for tests, fixtures, and documentation. File
paths named in the title, description, or comments are pinned as direct evidence. The
legacy v1 index remains available as an operational rollback; see the
[Relevant Files v2 rollout and rollback plan](docs/RELEVANT_FILES_V2_ROLLOUT_AND_ROLLBACK.md).

## Example refinement finding

The following shortened example illustrates the structure returned by Backlogr:

> **Existing survey data behavior is undefined**
>
> The ticket removes Surveys without specifying what happens to existing records.
>
> **Evidence:** the ticket description and the indexed Survey model.
>
> **Decision needed:** Should existing records be retained, hidden, or deleted?
>
> **Suggested clarification:** Specify the expected behavior for existing Survey and
> SurveyResponse records.
>
> **Verification:** The ticket explicitly defines retention and existing URL behavior.

Backlogr does not invent an answer to an unresolved product decision. It asks the team
for the missing decision and only proposes an acceptance criterion when the available
evidence already establishes the intended behavior.

## How GPT-5.6 is used

GPT-5.6 runs in two parts of the product:

- The Python service builds a structured repository profile during indexing.
- The backend analyzes ticket content together with the selected repository profile and
  retrieved code excerpts to generate summaries and refinement findings.

Several constraints make the output more reliable:

- analysis is limited to the ticket and context Backlogr actually retrieved;
- code-related findings must reference a selected Source and a validated indexed path;
- ticket text, comments, images, source profiles, and source files are labeled as
  distinct evidence types;
- refinement uses an analysis pass followed by a reviewer pass;
- unsupported evidence is removed before a finding reaches the UI;
- unresolved decisions become clarifying questions rather than invented requirements;
- the response follows a fixed schema and may return no findings when evidence is
  insufficient.

The default submitted configuration uses `gpt-5.6-terra` with low reasoning effort.

## How Codex accelerated development

Backlogr began as a project I designed and partially implemented before Build Week. I
already understood the product and its initial foundation; before continuing development,
I gave Codex access to the three existing services so it could inspect the architecture,
understand the codebase, and document the project's current state.

From there, I worked with GPT-5.6 through Codex as an implementation and review partner.
It helped plan the remaining work in milestones, implement and refactor features, write
tests, connect the Java backend to the Python indexing service, build relevant-context
retrieval, integrate GPT-5.6 structured outputs, and diagnose integrations such as
GitHub, Redis, and Railway deployment.

Codex also helped turn product decisions into working contracts across all three
repositories. Important decisions included:

- replacing a long general refinement report with atomic, reviewable findings;
- replacing automated test-case generation in the MVP interface with Relevant Files;
- requiring validated evidence for every displayed refinement finding;
- separating direct ticket evidence, repository evidence, and model inference;
- adding a viewer that connects a code-grounded finding to the retrieved file excerpt;
- allowing ticket-only analysis when repository context is unavailable rather than
  blocking the whole workflow.

After each phase, I reviewed the implementation, made my own adjustments and refactors,
and tested the completed workflows end to end. Product and architecture decisions were
reviewed and validated manually; generated changes were not accepted automatically.

## Architecture

```text
GitHub repository + issue
          |
          v
Angular web app (:4200)
          |
       REST + SSE
          v
Quarkus API (:8080) ---- PostgreSQL (production) / SQLite (local)
          |
     internal REST
          v
FastAPI code intelligence (:8000)
          |---- Voyage AI embeddings
          |---- ChromaDB code index
          |---- Redis cache
          `---- SQLite job/profile state
          |
          v
GPT-5.6 analysis -> structured findings, TL;DR, and relevant evidence
```

| Layer | Technology |
|---|---|
| Web | Angular 21, TypeScript 5.9, RxJS |
| Application API | Java 21, Quarkus, Hibernate ORM/Panache, Flyway, SmallRye JWT |
| Code intelligence | Python 3.12+, FastAPI, ChromaDB, Redis |
| Databases | PostgreSQL in production; SQLite for local API and index-job state |
| Repository integration | GitHub App API and webhooks |
| AI | OpenAI API, GPT-5.6, Voyage AI embeddings |
| Deployment | Railway |

## Fastest judge flow

1. Open the hosted Backlogr application from the Devpost submission.
2. Sign in with the credentials in Devpost's private testing instructions.
3. Open the workspace containing the Excalidraw sample.
4. Open one of the imported Excalidraw tickets.
5. Review the selected, indexed Excalidraw Source.
6. Open **Summary** to see a TL;DR briefing grounded in the available context.
7. Open **Refinement Findings** and run or inspect the evidence-backed findings.
8. Open **Relevant Files**, expand a result, and inspect the retrieved code excerpt.

## Run locally

Backlogr requires all three repositories for the complete code-grounded workflow. The
full prerequisites, environment variables, GitHub App configuration, commands, start
order, verification steps, and Railway notes are in [docs/setup.md](docs/setup.md).

The short version is:

```powershell
# 1. Code intelligence (from Code-themed) — needs VOYAGE_API_KEY and OPENAI_API_KEY
copy .env.example .env   # then add the two keys
docker compose up --build -d

# 2. Backend (from this repository)
copy .env.example .env
.\gradlew quarkusDev

# 3. Frontend (from BacklogrWeb)
npm install
npm start
```

Then open `http://localhost:4200`. The backend health endpoint is
`http://localhost:8080/q/health`; the code-intelligence health endpoint is
`http://localhost:8000/health`.

## Supported platforms and MVP limitations

- GitHub repositories and GitHub issues are the supported provider flow for this
  submission.
- The prepared experience targets modern desktop browsers.
- Jira, Linear, Azure DevOps, and Figma workflows are not part of the submitted MVP.
- Automated QA or test-case generation is outside the current MVP interface.
- Backlogr can analyze screenshots attached to tickets, but it cannot process or interpret
  video attachments in the current MVP.
- Branch selection is not yet supported; a repository is indexed from its default branch.
- Backlogr currently grounds analysis in a single code repository Source. Many context
  Sources that would strengthen refinement are not yet supported—among them similar or
  related tickets, pull requests, design files, requirements documents, and videos for
  ticket analysis. Broadening the set of Sources is a primary direction for improving
  finding quality.
- Repository indexing is asynchronous and is not instantaneous. It is usually a short
  wait during MVP testing, but the exact time depends on repository size and file mix;
  larger repositories take longer because Backlogr builds both the analysis context and
  attempts the isolated Relevant Files catalog before the Source becomes ready. A v2
  catalog failure does not invalidate a successfully built v1 analysis index.
- Analysis quality depends on the information present in the ticket, comments,
  screenshots, and retrieved repository context.
- Relevant-file retrieval is bounded and may not surface every affected file.
- Findings are recommendations for team review, not a guarantee of complete scope.

## Privacy and security

- Private repositories are supported only when the installed GitHub App has access.
- GitHub App credentials and OpenAI/Voyage keys are supplied through environment
  variables and must never be committed.
- The browser calls only the authenticated Quarkus API; the Python service is protected
  by a shared backend-to-backend bearer secret.
- Repository files are read for profiling and indexing. Chunks and embeddings are stored
  in the code-intelligence service's ChromaDB index; profiles and job state are stored in
  its SQLite database; Redis stores operational cache entries.
- Only the bounded repository profile and retrieved excerpts selected for an insight are
  sent to GPT-5.6 with the ticket context—not the entire repository in each request.
- Removing a Source from the current MVP removes its Backlogr metadata, but does not yet
  automatically purge the corresponding code-intelligence index. Do not connect a
  repository whose retention requirements are incompatible with that limitation.

## Project documentation

- [Local setup and deployment](docs/setup.md)
- [Architecture](docs/ARCHITECTURE.md)

## Build Week submission

Built by [Jim Galvan](https://github.com/JimGalvan) for **OpenAI Build Week 2026**.

- Category: **Developer Tools**
- Built with: **GPT-5.6**, **Codex**, and the **OpenAI API**
- Codex `/feedback` Session ID: `019f772e-decb-7941-96c0-50d486bcca94`

## License

Released under the [MIT License](LICENSE).
