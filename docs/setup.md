# Backlogr local setup

Backlogr runs as three repositories. This guide covers the complete local system and the
detailed configuration for the Quarkus backend in this repository.

| Repository | Role | Port |
|---|---|---:|
| [BacklogrWeb](https://github.com/JimGalvan/BacklogrWeb) | Angular frontend | 4200 |
| [BacklogrAPI](https://github.com/JimGalvan/BacklogrAPI) | Quarkus backend | 8080 |
| [Code-themed](https://github.com/JimGalvan/Code-themed) | FastAPI code intelligence | 8000 |

```text
Frontend (:4200) -- REST + SSE --> Backend (:8080) -- internal REST --> Code intelligence (:8000)
                                         |                                  |-- Redis (:6379)
                                         |                                  |-- ChromaDB
                                  PostgreSQL (production)                    `-- SQLite
                                  SQLite (local)
```

## Prerequisites

- Git
- Node.js compatible with Angular 21 and npm 10.9+
- Java 21 (the Gradle wrapper is included)
- Docker Desktop for the recommended Python-service setup
- Python 3.12+ if running the Python service without Docker
- An OpenAI API key
- A Voyage AI API key for code embeddings
- A GitHub App with repository contents and issues read access

PostgreSQL is required in production. Local backend development and tests use SQLite and
do not require a separate database server.

## Clone the repositories

```powershell
git clone https://github.com/JimGalvan/BacklogrWeb.git
git clone https://github.com/JimGalvan/BacklogrAPI.git
git clone https://github.com/JimGalvan/Code-themed.git
```

The commands below assume each terminal is opened in the corresponding repository root.

## 1. Configure the code-intelligence service

From `Code-themed`:

```powershell
copy .env.example .env
```

At minimum, set:

| Variable | Required | Default | Purpose |
|---|---|---|---|
| `VOYAGE_API_KEY` | Yes | — | Embeddings for indexing and retrieval |
| `OPENAI_API_KEY` | Yes | — | GPT-5.6 repository profiling |
| `CODE_INTELLIGENCE_SERVICE_SECRET` | Deployed only | `development-only-change-me` | Authenticates backend calls |
| `LLM_PROVIDER` | No | `OPENAI` | Repository-profile provider |
| `OPENAI_MODEL` | No | `gpt-5.6-terra` | Repository-profile model |
| `OPENAI_REASONING_EFFORT` | No | `low` | Model reasoning effort |
| `REDIS_URL` | Production | — | Full Redis connection URL |
| `REDIS_HOST` / `REDIS_PORT` | No | `localhost` / `6379` | Local Redis fallback |
| `CHROMA_PATH` | No | `./chroma_db` | ChromaDB storage directory |
| `DATABASE_URL` | No | `sqlite+aiosqlite:///./app.db` | Index job/profile database |

Do not commit the completed `.env` file.

### Recommended: run with Docker

```powershell
docker compose up --build -d
curl http://localhost:8000/health
```

Expected health response:

```json
{"status":"ok"}
```

### Alternative: run with Python

Start Redis first, then:

```powershell
python -m venv .venv
.venv\Scripts\pip install -r requirements.txt
.venv\Scripts\uvicorn main:app --port 8000
```

## 2. Configure the backend

From `BacklogrAPI`:

```powershell
copy .env.example .env
```

### Backend environment variables

| Variable | Required | Default | Purpose |
|---|---|---|---|
| `OPENAI_API_KEY` | Yes | — | GPT-5.6 ticket insights |
| `GITHUB_APP_ID` | Yes | — | GitHub App identifier |
| `GITHUB_APP_SLUG` | Yes | `backlogr` | App slug used in install URLs |
| `GITHUB_APP_CLIENT_ID` | Yes | — | OAuth client ID |
| `GITHUB_APP_CLIENT_SECRET` | Yes | — | OAuth client secret |
| `GITHUB_APP_PRIVATE_KEY` | Yes | — | PKCS#8 PEM value |
| `GITHUB_APP_WEBHOOK_SECRET` | Yes | `development-webhook-secret` | Verifies GitHub webhooks |
| `AUTHORIZATION_STATE_SECRET` | Yes | `development-only-change-me` | Signs OAuth state |
| `AI_PROVIDER` | No | `OPENAI` | `OPENAI` or `GEMINI` |
| `OPENAI_MODEL` | No | `gpt-5.6-terra` | Insight model |
| `OPENAI_REASONING_EFFORT` | No | `low` | Model reasoning effort |
| `GEMINI_API_KEY` / `GEMINI_MODEL` | Gemini only | — / `gemini-2.5-flash` | Alternative model provider |
| `CODE_INTELLIGENCE_URL` | No | `http://localhost:8000` | Python-service base URL |
| `CODE_INTELLIGENCE_SERVICE_SECRET` | Deployed only | `development-only-change-me` | Must match the Python service |
| `INSIGHT_CACHE_ENABLED` | No | `false` | Enables completed-result caching |
| `REDIS_URL` | When cache enabled | `redis://localhost:6379` | Redis connection URL |
| `INSIGHT_CACHE_TTL_SECONDS` | No | `86400` | Completed insight cache lifetime |
| `FRONTEND_URL` | No | `http://localhost:4200/` | OAuth redirect target |
| `CORS_ORIGINS` | No | local frontend | Allowed browser origins |
| `DB_URL` / `DB_USER` / `DB_PASSWORD` | Production | — | PostgreSQL connection |
| `JWT_PUBLIC_KEY` / `JWT_PRIVATE_KEY` | Production | — | JWT signing keys |

Local development uses a SQLite file. Flyway migrations run automatically when Quarkus
starts; no separate database initialization or migration command is required.

### Create the GitHub App

1. In GitHub, open **Settings → Developer settings → GitHub Apps → New GitHub App**.
2. Set the homepage URL to `http://localhost:4200`.
3. Set the callback URL to
   `http://localhost:8080/api/v1/connections/authorization/callback`.
4. Enable **Request user authorization (OAuth) during installation**.
5. Grant repository permissions `Contents: Read-only`, `Metadata: Read-only`, and
   `Issues: Read-only`.
6. Create the App and record its App ID, Client ID, client secret, and slug.
7. Generate a private key and webhook secret.

Save the downloaded private key as `github-private-key.pem` in the backend root, then
run:

```powershell
.\setup\configure-github-private-key.bat
```

To use a key stored elsewhere:

```powershell
.\setup\configure-github-private-key.bat "C:\Users\you\Downloads\backlogr-dev.pem"
```

The helper converts GitHub's PKCS#1 key to the PKCS#8 format required by the backend and
writes the single-line escaped value expected by `.env`. It requires `openssl` on
`PATH`; Git for Windows includes it. Restart the backend after changing the key.

### Shared service secret

`CODE_INTELLIGENCE_SERVICE_SECRET` must be identical in the backend and Python service.
The local defaults already match. For a deployment, generate a strong value and set it
on both services:

```powershell
[Convert]::ToBase64String((1..32 | ForEach-Object { Get-Random -Maximum 256 }))
```

A mismatch returns `401` from the Python service. Backlogr remains usable, but insight
requests fall back to ticket-only context.

### Start and verify the backend

```powershell
.\gradlew quarkusDev
```

The API starts at `http://localhost:8080`. Quarkus dev mode runs Flyway migrations and
watches source files for changes.

```powershell
curl http://localhost:8080/q/health
```

Expected: a JSON response with `"status": "UP"`. Swagger UI is available at
`http://localhost:8080/q/swagger-ui`.

## 3. Configure and run the frontend

From `BacklogrWeb`:

```powershell
npm install
npm start
```

The frontend starts at `http://localhost:4200` and targets the local backend at
`http://localhost:8080` in the development environment configuration.

## Start order

1. Start code intelligence and verify `http://localhost:8000/health`.
2. Start the backend and verify `http://localhost:8080/q/health`.
3. Start the frontend and open `http://localhost:4200`.

The backend degrades gracefully if code intelligence is unavailable: ticket insights
still run without code grounding. The frontend requires the backend.

## Create sample data locally

1. Register or sign in through the frontend.
2. Connect the GitHub App and grant it access to a repository.
3. Add that repository as a workspace Source.
4. Wait for the Source status to reach `READY`.
5. Import a GitHub issue URL from a repository available to the App installation.
6. Open the ticket and select the indexed Source as context.
7. Run TL;DR and Refinement, then inspect Relevant Files.

The prepared Excalidraw account and completed analyses are deployment data and are not
included in this public repository.

## Tests

Backend tests use a throwaway SQLite database:

```powershell
.\gradlew test
```

Code-intelligence tests:

```powershell
.venv\Scripts\python -m unittest discover -s tests
```

Frontend tests:

```powershell
npm test
```

## Production notes

### Backend on Railway

1. Deploy this repository. Railway reads `railway.toml`, builds the `Dockerfile`, and
   checks `/q/health`.
2. Add Railway PostgreSQL and set:
   - `DB_URL=jdbc:postgresql://${{Postgres.PGHOST}}:${{Postgres.PGPORT}}/${{Postgres.PGDATABASE}}`
   - `DB_USER=${{Postgres.PGUSER}}`
   - `DB_PASSWORD=${{Postgres.PGPASSWORD}}`
3. Set the JWT keys, OpenAI key, GitHub App values, frontend URL, code-intelligence URL,
   and shared service secret.
4. Change the GitHub App callback to the deployed backend callback URL.

Railway's `DATABASE_URL` is a `postgresql://` URL and cannot be passed directly to
Quarkus; the JDBC URL must include the `jdbc:` prefix shown above.

### Code intelligence on Railway

1. Deploy `Code-themed` and add Railway Redis.
2. Attach a persistent volume mounted at `/data` for ChromaDB and SQLite.
3. Keep the service at one replica because its index is file-backed.
4. Set its Voyage, OpenAI, Redis, and shared-secret values.
5. Point the backend's `CODE_INTELLIGENCE_URL` to the deployed service.
