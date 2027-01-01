# 0001: Changes to the specification for the first release

Status: accepted, 2027-01-01

| Decision | Reason | Revisit when |
|---|---|---|
| No Redis, Prometheus, Grafana or separate worker | One user; PostgreSQL can hold the task queue | Measured load requires them |
| Backend runs on the host and never gets the Docker socket | The socket gives root access to the host | Design a restricted runner before the coding agent |
| Cloud model planned for the main agent; finance and private data stay local | 8 GB VRAM limits local models | Local tool calling is good enough |
| Telegram is part of the MVP (section 18), with long polling and a single allowed user ID | Proves the remote workflow early. Bot chats are not end-to-end encrypted | - |
| Session cookie login instead of JWT and roles | Single user | A second user is needed |
| Tool definitions will be a field of `AIRequest`; no `generateWithTools` | One code path per provider | - |

The provider interface currently has only `stream`. Add tool calls and embeddings with the features that use them.
Login is not built yet, so both apps bind to 127.0.0.1. Add it before any remote access.
