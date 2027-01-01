CREATE EXTENSION IF NOT EXISTS vector;

CREATE TABLE conversations (
    id         uuid PRIMARY KEY,
    title      text NOT NULL,
    created_at timestamptz NOT NULL
);

CREATE TABLE messages (
    id              bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    conversation_id uuid NOT NULL REFERENCES conversations (id) ON DELETE CASCADE,
    role            text NOT NULL CHECK (role IN ('USER', 'ASSISTANT')),
    content         text NOT NULL,
    created_at      timestamptz NOT NULL
);

CREATE INDEX messages_conversation_idx ON messages (conversation_id, id);
