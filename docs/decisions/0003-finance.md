# 0003: Finance entries

Status: accepted, 2027-01-01

- `/money` always uses the local model and is not stored in chat history, so financial text does not reach a cloud model.
- The model returns JSON constrained by a schema. Kotlin parses the amount, and the user confirms before anything is saved.
- Totals and balances are computed by the backend. Amounts are whole rupiah.
- This is structured output, not general tool calling. Add tool calling with the agent runtime.

Not built: financial goals, statement import, other currencies.
