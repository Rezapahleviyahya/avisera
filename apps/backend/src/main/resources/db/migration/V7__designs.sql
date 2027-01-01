CREATE TABLE designs (
    id         bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name       text NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE design_versions (
    id         bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    design_id  bigint NOT NULL REFERENCES designs (id) ON DELETE CASCADE,
    request    text NOT NULL,
    script     text NOT NULL DEFAULT '',
    status     text NOT NULL CHECK (status IN ('WRITING', 'READY', 'RUNNING', 'RENDERED', 'FAILED')),
    error      text NOT NULL DEFAULT '',
    created_at timestamptz NOT NULL DEFAULT now()
);
