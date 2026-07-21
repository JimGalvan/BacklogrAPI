# Backlogr Backend

Quarkus (Java 21) REST API behind Backlogr. It owns workspaces, tickets, provider
connections and authentication, and it produces the AI ticket insights — TL;DR, test
cases, and refinement analysis — streamed to the frontend as Server-Sent Events.

## How it fits together

```
Angular frontend (:4200)
        │  REST + SSE
This service, Quarkus (:8080)
        ├── PostgreSQL (prod) / SQLite file (local)
        ├── GitHub App          — sign-in and repository access
        ├── OpenAI              — ticket insights
        └── Code intelligence service (:8000) — code context for prompts
```

Running all three services together for the first time? Start with
[docs/SETUP.md](docs/SETUP.md), which covers the accounts to create and the start order.

When a ticket analysis runs, this service loads the ticket and its comments, asks the
code-intelligence service for relevant code excerpts, and sends the combined context to
the model. If the code-intelligence service is unreachable the analysis still runs, just
without code grounding.

## Required accounts

| Account | Used for | Where to get it |
|---|---|---|
| **OpenAI** | Ticket insights (recommended model: `gpt-5.6-terra`, low reasoning — cheap and fast) | https://platform.openai.com → API keys |
| **GitHub App** | User sign-in and reading connected repositories | See below |

Google Gemini works as an alternative (`AI_PROVIDER=GEMINI` + `GEMINI_API_KEY`).

### Creating the GitHub App

1. GitHub → **Settings → Developer settings → GitHub Apps → New GitHub App**.
2. **Homepage URL**: `http://localhost:4200`.
3. **Callback URL**: `http://localhost:8080/api/v1/connections/authorization/callback`.
4. Enable **Request user authorization (OAuth) during installation**.
5. **Repository permissions**: `Contents: Read-only`, `Metadata: Read-only`,
   `Issues: Read & write`.
6. Create the app, then note the **App ID**, **Client ID**, and the app **slug** (the
   name in its URL). Generate a **client secret** and a **private key** (downloads a
   `.pem`), and set a **webhook secret**.

Put the values in `.env` (see below). For the private key, save the downloaded `.pem` as
`github-private-key.pem` in the repository root and run:

```powershell
.\setup\configure-github-private-key.bat
```

To use a key stored elsewhere, pass its path:

```powershell
.\setup\configure-github-private-key.bat "C:\Users\you\Downloads\backlogr-dev.pem"
```

The helper does two things `.env` requires: it collapses the PEM onto a single line with
escaped newlines, and it converts the key from PKCS#1 to PKCS#8. GitHub issues PKCS#1
keys (`-----BEGIN RSA PRIVATE KEY-----`), which this backend cannot decode — an
unconverted key fails at sign-in with `Unable to decode key`. Conversion needs `openssl`
on your PATH (Git for Windows includes it). Restart the backend afterwards.

Railway variables support real multiline values, so the PEM can be pasted there directly
— but it still has to be a **PKCS#8** key.

## Environment variables

```powershell
copy .env.example .env
```

| Variable | Required | Default | Purpose |
|---|---|---|---|
| `OPENAI_API_KEY` | **Yes** | — | Ticket insights |
| `GITHUB_APP_ID` | **Yes** | — | GitHub App identifier |
| `GITHUB_APP_SLUG` | **Yes** | `backlogr` | App slug, used to build install URLs |
| `GITHUB_APP_CLIENT_ID` | **Yes** | — | OAuth client id |
| `GITHUB_APP_CLIENT_SECRET` | **Yes** | — | OAuth client secret |
| `GITHUB_APP_PRIVATE_KEY` | **Yes** | — | PKCS#8 PEM, single line (use the helper) |
| `GITHUB_APP_WEBHOOK_SECRET` | **Yes** | `development-webhook-secret` | Verifies GitHub webhooks |
| `AUTHORIZATION_STATE_SECRET` | **Yes** | `development-only-change-me` | Signs the OAuth state parameter |
| `AI_PROVIDER` | No | `OPENAI` | `OPENAI` or `GEMINI` |
| `OPENAI_MODEL` | No | `gpt-5.6-terra` | Insight model |
| `OPENAI_REASONING_EFFORT` | No | `low` | Keep `low` for cost |
| `GEMINI_API_KEY` / `GEMINI_MODEL` | Only if `AI_PROVIDER=GEMINI` | — / `gemini-2.5-flash` | Gemini access |
| `CODE_INTELLIGENCE_URL` | No | `http://localhost:8000` | Code-intelligence service |
| `CODE_INTELLIGENCE_SERVICE_SECRET` | Deployed only | `development-only-change-me` | See [below](#the-shared-service-secret) |
| `INSIGHT_CACHE_ENABLED` | No | `false` | Reuses completed insight-tab responses |
| `REDIS_URL` | When cache enabled | `redis://localhost:6379` | Same Redis deployment used by Code-themed |
| `INSIGHT_CACHE_TTL_SECONDS` | No | `86400` | Completed insight cache lifetime |
| `FRONTEND_URL` | No | `http://localhost:4200/` | OAuth redirect target |
| `DB_URL` / `DB_USER` / `DB_PASSWORD` | Production only | — | PostgreSQL connection |
| `JWT_PUBLIC_KEY` / `JWT_PRIVATE_KEY` | Production only | — | RSA PEM contents for signing |

Local development needs none of the production rows: dev and test use a SQLite file and
the RSA key pair checked in at `src/main/resources/{publicKey,privateKey}.pem`.

For the optional insight cache, start Code-themed's Redis with
`docker compose up -d redis`, set `INSIGHT_CACHE_ENABLED=true`, and restart this backend.
The cache is fail-open: stopping Redis makes requests generate normally instead of failing.

### The shared service secret

`CODE_INTELLIGENCE_SERVICE_SECRET` is the bearer token this backend sends to the
code-intelligence service, which has no user accounts of its own — the secret is what
stops anyone who can reach that service from indexing repositories or reading your code
context. Both sides must hold the identical value.

**Locally you can skip it.** Both default to `development-only-change-me`, so they
already agree.

**When deploying, set a real one** on both services. Generate a value:

```powershell
[Convert]::ToBase64String((1..32 | ForEach-Object { Get-Random -Maximum 256 }))
```

A mismatch makes every code-context call fail with `401`. That is not fatal — analyses
fall back to ticket-only context — so it shows up as insights that quietly stop
referencing your code rather than as an obvious error.

## Run it

```powershell
.\gradlew quarkusDev
```

The API is then on http://localhost:8080. Dev mode watches for changes, and the Quarkus
Dev UI is at http://localhost:8080/q/dev/.

Build a runnable jar:

```powershell
.\gradlew build
java -jar build\quarkus-app\quarkus-run.jar
```

## Smoke test

```powershell
curl http://localhost:8080/q/health
```

Expected: a JSON body with `"status": "UP"`. The OpenAPI/Swagger UI is at
http://localhost:8080/q/swagger-ui.

Once the frontend is running and you have signed in with GitHub, the full path is:
open a ticket → **Insights** → **Refinement** → **Run**. Tokens stream in as the model
generates them.

## Running the tests

```powershell
.\gradlew test
```

Tests use a throwaway SQLite database (`backlogr-test.db`) recreated on each run.

## Deploying to Railway

1. New service → deploy from this repository. Railway reads `railway.toml`, which builds
   the `Dockerfile` and health-checks `/q/health`.
2. Add a **Railway PostgreSQL** database, then set the datasource variables using
   Railway's variable references so they track the database automatically:
   - `DB_URL` = `jdbc:postgresql://${{Postgres.PGHOST}}:${{Postgres.PGPORT}}/${{Postgres.PGDATABASE}}`
   - `DB_USER` = `${{Postgres.PGUSER}}`
   - `DB_PASSWORD` = `${{Postgres.PGPASSWORD}}`

   Note the `jdbc:` prefix — Railway's own `DATABASE_URL` is a `postgresql://` URL and
   cannot be used directly. Flyway migrates the schema on first start.
3. Set `JWT_PUBLIC_KEY` and `JWT_PRIVATE_KEY` to the contents of an RSA key pair. To
   reuse the development pair, paste the contents of
   `src/main/resources/publicKey.pem` and `privateKey.pem`; generate a fresh pair for
   anything long-lived.
4. Set `OPENAI_API_KEY`, all `GITHUB_APP_*` values, `AUTHORIZATION_STATE_SECRET`,
   `FRONTEND_URL` (your deployed frontend), `CODE_INTELLIGENCE_URL` (the deployed
   code-intelligence service) and a matching `CODE_INTELLIGENCE_SERVICE_SECRET`.
5. Update the GitHub App's callback URL to
   `https://<your-backend>.up.railway.app/api/v1/connections/authorization/callback`.
