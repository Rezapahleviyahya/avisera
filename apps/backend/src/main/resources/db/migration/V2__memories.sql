CREATE TABLE memories (
    id              bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    content         text NOT NULL,
    conversation_id uuid REFERENCES conversations (id) ON DELETE SET NULL, -- set for a saved chat
    local_only      boolean NOT NULL,
    created_at      timestamptz NOT NULL
);
