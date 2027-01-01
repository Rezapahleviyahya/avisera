CREATE TABLE financial_accounts (
    id              bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name            text NOT NULL,
    opening_balance bigint NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX financial_accounts_name_idx ON financial_accounts (lower(name));
INSERT INTO financial_accounts (name) VALUES ('Cash');

-- Amounts are whole rupiah.
CREATE TABLE transactions (
    id            bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    type          text NOT NULL CHECK (type IN ('EXPENSE', 'INCOME', 'TRANSFER')),
    amount        bigint NOT NULL CHECK (amount > 0),
    category      text NOT NULL,
    description   text NOT NULL,
    account_id    bigint NOT NULL REFERENCES financial_accounts (id),
    to_account_id bigint REFERENCES financial_accounts (id),
    occurred_on   date NOT NULL,
    CHECK ((type = 'TRANSFER') = (to_account_id IS NOT NULL)),
    CHECK (to_account_id IS DISTINCT FROM account_id)
);
CREATE INDEX transactions_date_idx ON transactions (occurred_on);

CREATE TABLE budgets (
    category      text PRIMARY KEY,
    monthly_limit bigint NOT NULL CHECK (monthly_limit > 0)
);
