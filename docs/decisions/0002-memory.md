# 0002: Memory is saved on command

Status: accepted, 2027-01-01

`/remember <fact>` saves a fact, `/remember` saves the current chat as text, and `/remember-local` limits
either one to the local model. Saved memories go into every chat, newest first, up to 12,000 characters
for Ollama and 100,000 for cloud models.

Not built: automatic extraction, importance scoring, expiry and semantic search (spec section 6).
Add pgvector search when memories regularly exceed the local budget.
