ALTER TABLE notes
    ADD COLUMN remind_date  date,
    ADD COLUMN remind_time  time,
    ADD COLUMN journal_date date UNIQUE,
    ADD CHECK (remind_time IS NULL OR remind_date IS NOT NULL);

ALTER TABLE calendar_events ADD COLUMN description text NOT NULL DEFAULT '';
