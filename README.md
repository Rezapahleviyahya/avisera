# Avisera

Self-hosted personal AI assistant. The full plan is in [docs/architecture/specification.md](docs/architecture/specification.md).
Current state: web chat with saved conversations, using Ollama, Gemini, DeepSeek, Claude or OpenAI.

## Requirements
Java 21, Node 24 or newer, Docker, and [Ollama](https://ollama.com).

## Setup
1. `cp .env.example .env` and set `POSTGRES_PASSWORD` (skip if `.env` exists).
2. Install Ollama: `curl -fsSL https://ollama.com/install.sh | sh`
3. `ollama pull qwen3.5:4b`

## Run
```bash
docker compose up -d
(cd apps/backend && ./gradlew bootRun)                 # http://127.0.0.1:8080
(cd apps/frontend && npm install && npm run dev)       # http://127.0.0.1:3000
```

## Models
Add a key to `.env`, restart the backend, then pick the model next to the message box.

| Provider | Key | Model list |
|---|---|---|
| Ollama (local) | none | `OLLAMA_MODELS` |
| Gemini | `GEMINI_API_KEY` ([get one](https://aistudio.google.com/apikey)) | `GEMINI_MODELS` |
| DeepSeek | `DEEPSEEK_API_KEY` | `DEEPSEEK_MODELS` |
| Claude | `ANTHROPIC_API_KEY` | `ANTHROPIC_MODELS` |
| OpenAI or compatible | `OPENAI_API_KEY` | `OPENAI_MODELS` |

A cloud model receives the recent history of the conversation, including replies from local models.
Start a new chat before switching to a cloud model if the earlier messages are private.

## Memory
| Type this | Result |
|---|---|
| `/remember I use Unity 6` | Saves the fact for all chats |
| `/remember` | Saves the whole current chat |
| `/remember-local ...` | Same, but only the local model sees it |

Delete memories in the sidebar.

## Finance
In the chat, type `/money lunch 35k`, `/money gaji 8jt masuk bank` or `/money topup gopay 100rb dari bank`,
check the entry and press Save. `/money how much did I spend this month?` shows this month's totals.
Accounts, budgets and history are on the Finance page. Amounts are rupiah; dates use Asia/Jakarta.

## Notes and calendar
| In the chat | Result |
|---|---|
| `/note buy a new SSD` | Saved to the Notes page |
| `/schedule study AWS tomorrow 8pm` | Proposes an event; press Save to add it to the Calendar |

- A note can have an optional reminder date, which shows on the calendar.
- "Today's journal" opens one journal entry per day.
- "Enhance with AI" (notes and event descriptions) uses the local model unless you choose another.

Events can repeat daily, on chosen weekdays, days of the month or dates of the year, with an optional end.
Editing or deleting changes the whole series. `/schedule gym every monday 7am` also works.

There are no reminder notifications yet.

## Sign in and project access
Sign in with `AVISERA_PASSWORD` from `.env`. Pick a project, or "All projects", in the chat header to let the model
list, search and read files. It cannot change or run anything.

- Projects are the Git repositories directly inside `~/Projects` (change with `PROJECTS_ROOT`).
- Git-ignored files and common secret files are hidden. A secret written inside a tracked file is not.
- With a cloud model, the files it reads are sent to that provider.

## Design (3D models)
Needs the Blender Flatpak and a Gemini key. On the Design page: describe a model, review the script, press
**Run in Blender**, ask for changes, then export the version you like to `Assets/AviseraModels` in a Unity project.

- Blender runs in a Flatpak sandbox with no network and no access to other files.
- Your description, the script, its render and any reference picture are sent to Google.
- The default model is `gemini-helium`; the free tier allowed 20 requests a day (January 2027).
  Set `DESIGN_MODEL` in `.env` to use another.
- Versions are kept in `~/blender-assets/avisera`.

## Check
```bash
(cd apps/backend && ./gradlew build)                   # needs Docker for Testcontainers
(cd apps/frontend && npm run lint && npm run build)
```

Both apps use plain HTTP and listen on 127.0.0.1 only; do not expose them.
