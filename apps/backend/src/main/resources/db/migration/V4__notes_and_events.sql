CREATE TABLE notes (
    id         bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    content    text NOT NULL,
    updated_at timestamptz NOT NULL DEFAULT now()
);

-- Dates and times are Asia/Jakarta wall-clock values. No time means all day.
CREATE TABLE calendar_events (
    id         bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    title      text NOT NULL,
    event_date date NOT NULL,
    start_time time
);
CREATE INDEX calendar_events_date_idx ON calendar_events (event_date);
