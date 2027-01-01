-- event_date is the first day of a repeating event.
-- repeat_days holds weekdays (1 = Monday), days of the month, or month*100+day for yearly, comma-separated.
ALTER TABLE calendar_events
    ADD COLUMN repeat       text NOT NULL DEFAULT 'NONE' CHECK (repeat IN ('NONE', 'DAILY', 'WEEKLY', 'MONTHLY', 'YEARLY')),
    ADD COLUMN repeat_days  text NOT NULL DEFAULT '',
    ADD COLUMN repeat_until date;
