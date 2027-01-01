"use client";

import { FormEvent, useCallback, useEffect, useState } from "react";
import { Page } from "@/components/nav";
import { Summary, getJson, remove, sendJson } from "@/lib/api";
import { CATEGORIES, TransactionForm, rupiah } from "./transaction-form";

/** Today in Asia/Jakarta as YYYY-MM-DD. */
const today = () => new Intl.DateTimeFormat("en-CA", { timeZone: "Asia/Jakarta" }).format(new Date());

export function Finance() {
  const [month, setMonth] = useState(""); // empty means the current month
  const [summary, setSummary] = useState<Summary>();
  const [date, setDate] = useState("");
  const [error, setError] = useState<string>();

  const load = useCallback(
    () =>
      getJson<Summary>(`/finance/summary${month ? `?month=${month}` : ""}`)
        .then((s) => {
          setSummary(s);
          setDate(today());
          setError(undefined);
        })
        .catch((e: Error) => setError(e.message)),
    [month],
  );

  useEffect(() => {
    load();
  }, [load]);

  async function change(action: () => Promise<void>) {
    try {
      await action();
      await load();
    } catch (e) {
      setError(e instanceof Error ? e.message : String(e));
    }
  }

  function submit(event: FormEvent<HTMLFormElement>, send: (data: FormData) => Promise<void>) {
    event.preventDefault();
    const form = event.currentTarget;
    change(async () => {
      await send(new FormData(form));
      form.reset();
    });
  }

  return (
    <Page title="Finance" subtitle="Income, spending, accounts and monthly budgets.">
      {error && <p role="alert" className="alert">{error}</p>}
      {summary && (
        <>
          <input
            aria-label="Month"
            type="month"
            className="field"
            value={summary.month}
            onChange={(e) => setMonth(e.target.value)}
          />
          <section className="grid gap-3 sm:grid-cols-3">
            {[
              ["Income", summary.income],
              ["Spending", summary.expense],
              ["Net", summary.income - summary.expense],
            ].map(([label, value]) => (
              <div key={label} className="card">
                <p className="text-sm text-muted">{label}</p>
                <p className="mt-1 font-serif text-2xl font-semibold tabular-nums">{rupiah(Number(value))}</p>
              </div>
            ))}
          </section>

          <section className="card">
            <h2 className="card-title">Add a transaction</h2>
            <TransactionForm
              key={date}
              accounts={summary.accounts}
              onSaved={load}
              initial={{ type: "EXPENSE", amount: 0, category: "FOOD", description: "", accountId: 0, toAccountId: null, date }}
            />
          </section>

          <div className="grid gap-5 lg:grid-cols-2">
            <section className="card">
              <h2 className="card-title">Accounts</h2>
              <ul className="mb-4 divide-y divide-line">
                {summary.accounts.map((a) => (
                  <li key={a.id} className="flex justify-between py-2">
                    <span>{a.name}</span>
                    <span className="tabular-nums">{rupiah(a.balance)}</span>
                  </li>
                ))}
              </ul>
              <form
                className="flex flex-wrap gap-2"
                onSubmit={(e) =>
                  submit(e, (d) =>
                    sendJson("POST", "/finance/accounts", { name: d.get("name"), openingBalance: Number(d.get("balance")) }),
                  )
                }
              >
                <input name="name" aria-label="Account name" required maxLength={40} placeholder="Bank, GoPay…" className="field min-w-0 flex-1" />
                <input name="balance" aria-label="Opening balance" type="number" placeholder="Opening balance" className="field w-40" />
                <button className="btn">Add account</button>
              </form>
            </section>

            <section className="card">
              <h2 className="card-title">Spending and budgets</h2>
              <div className="mb-4 space-y-3">
                {summary.categories.length === 0 && <p className="text-sm text-muted">Nothing spent yet.</p>}
                {summary.categories.map((c) => (
                  <div key={c.category}>
                    <div className="flex items-center gap-2 text-sm">
                      <span className="flex-1">{c.category}</span>
                      <span className={`tabular-nums ${c.limit !== null && c.spent > c.limit ? "font-semibold text-danger" : ""}`}>
                        {rupiah(c.spent)}
                        {c.limit !== null && ` of ${rupiah(c.limit)}`}
                      </span>
                      {c.limit !== null && (
                        <button
                          aria-label={`Remove ${c.category} budget`}
                          className="link text-muted"
                          onClick={() => change(() => remove(`/finance/budgets/${c.category}`))}
                        >
                          ×
                        </button>
                      )}
                    </div>
                    {c.limit !== null && (
                      <div
                        role="progressbar"
                        aria-label={`${c.category} budget used`}
                        aria-valuemax={c.limit}
                        aria-valuenow={c.spent}
                        className="mt-1 h-1.5 overflow-hidden rounded-full bg-soft"
                      >
                        <div
                          className={`h-full ${c.spent > c.limit ? "bg-danger" : "bg-accent"}`}
                          style={{ width: `${Math.min(100, (c.spent / c.limit) * 100)}%` }}
                        />
                      </div>
                    )}
                  </div>
                ))}
              </div>
              <form
                className="flex flex-wrap gap-2"
                onSubmit={(e) =>
                  submit(e, (d) =>
                    sendJson("PUT", `/finance/budgets/${d.get("category")}`, { monthlyLimit: Number(d.get("limit")) }),
                  )
                }
              >
                <select name="category" aria-label="Budget category" className="field">
                  {CATEGORIES.EXPENSE.map((c) => (
                    <option key={c}>{c}</option>
                  ))}
                </select>
                <input name="limit" aria-label="Monthly limit" type="number" min={1} required placeholder="Monthly limit" className="field min-w-0 flex-1" />
                <button className="btn">Set budget</button>
              </form>
            </section>
          </div>

          <section className="card">
            <h2 className="card-title">Transactions</h2>
            {summary.transactions.length === 0 && <p className="text-sm text-muted">None this month.</p>}
            <div className="divide-y divide-line">
              {summary.transactions.map((t) => (
                <div key={t.id} className="flex items-center gap-3 py-2 text-sm">
                  <span className="text-muted tabular-nums">{t.date}</span>
                  <span className="min-w-0 flex-1 truncate">
                    {t.type === "TRANSFER" ? `${t.account} → ${t.toAccount}` : `${t.category} (${t.account})`} {t.description}
                  </span>
                  <span className="font-medium tabular-nums">
                    {t.type === "INCOME" ? "+" : t.type === "EXPENSE" ? "−" : ""}
                    {rupiah(t.amount)}
                  </span>
                  <button
                    aria-label="Delete transaction"
                    className="link link-danger"
                    onClick={() => window.confirm("Delete this transaction?") && change(() => remove(`/finance/transactions/${t.id}`))}
                  >
                    ×
                  </button>
                </div>
              ))}
            </div>
          </section>
        </>
      )}
    </Page>
  );
}
