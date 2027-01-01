# 0004: Notes and calendar

Status: accepted, 2027-01-01

- `/note` saves text without calling a model. `/schedule` uses the local model and the user confirms the event.
  Neither is stored in chat history.
- Events hold Asia/Jakarta wall-clock date and time. No end time or recurrence yet.
- Reminder delivery waits for the Telegram integration.

- The calendar reads note reminders from `notes`; they are not copied into `calendar_events`.
- A journal entry is a note with a unique `journal_date`.
- AI enhance defaults to the local model and never replaces text without the user accepting it.
