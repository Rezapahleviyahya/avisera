"use client";

import { FormEvent, useCallback, useEffect, useState } from "react";
import { PageHeader } from "@/components/nav";
import { Summary, getJson, remove, sendJson } from "@/lib/api";
import { CATEGORIES, TransactionForm, field, rupiah } from "./transaction-form";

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
    <main className="mx-auto max-w-3xl space-y-6 p-4">
      <PageHeader title="Finance" />
      {error && <p role="alert" className="text-red-500">{error}</p>}
      {summary && (
        <>
          <section className="flex flex-wrap items-center gap-4">
            <input
              aria-label="Month"
              type="month"
              className={field}
              value={summary.month}
              onChange={(e) => setMonth(e.target.value)}
            />
            <span>Income {rupiah(summary.income)}</span>
            <span>Spending {rupiah(summary.expense)}</span>
          </section>

          <section className="space-y-2">
            <h2 className="font-semibold">Add a transaction</h2>
            <TransactionForm
              key={date}
              accounts={summary.accounts}
              onSaved={load}
              initial={{ type: "EXPENSE", amount: 0, category: "FOOD", description: "", accountId: 0, toAccountId: null, date }}
            />
          </section>

          <section className="space-y-2">
            <h2 className="font-semibold">Accounts</h2>
            <ul>
              {summary.accounts.map((a) => (
                <li key={a.id}>
                  {a.name}: {rupiah(a.balance)}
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
              <input name="name" aria-label="Account name" required maxLength={40} placeholder="Bank, GoPay…" className={field} />
              <input name="balance" aria-label="Opening balance" type="number" placeholder="Opening balance" className={field} />
              <button className={field}>Add account</button>
            </form>
          </section>

          <section className="space-y-2">
            <h2 className="font-semibold">Spending and budgets</h2>
            {summary.categories.map((c) => (
              <div key={c.category}>
                <div className="flex gap-2">
                  <span className="flex-1">{c.category}</span>
                  <span className={c.limit !== null && c.spent > c.limit ? "text-red-500" : ""}>
                    {rupiah(c.spent)}
                    {c.limit !== null && ` of ${rupiah(c.limit)}`}
                  </span>
                  {c.limit !== null && (
                    <button
                      aria-label={`Remove ${c.category} budget`}
                      onClick={() => change(() => remove(`/finance/budgets/${c.category}`))}
                    >
                      ×
                    </button>
                  )}
                </div>
                {c.limit !== null && <progress className="w-full" max={c.limit} value={c.spent} />}
              </div>
            ))}
            <form
              className="flex flex-wrap gap-2"
              onSubmit={(e) =>
                submit(e, (d) =>
                  sendJson("PUT", `/finance/budgets/${d.get("category")}`, { monthlyLimit: Number(d.get("limit")) }),
                )
              }
            >
              <select name="category" aria-label="Budget category" className={field}>
                {CATEGORIES.EXPENSE.map((c) => (
                  <option key={c}>{c}</option>
                ))}
              </select>
              <input name="limit" aria-label="Monthly limit" type="number" min={1} required placeholder="Monthly limit" className={field} />
              <button className={field}>Set budget</button>
            </form>
          </section>

          <section>
            <h2 className="font-semibold">Transactions</h2>
            {summary.transactions.length === 0 && <p className="opacity-60">None this month.</p>}
            {summary.transactions.map((t) => (
              <div key={t.id} className="flex gap-2 border-b border-zinc-500/20 py-1">
                <span>{t.date}</span>
                <span className="min-w-0 flex-1 truncate">
                  {t.type === "TRANSFER" ? `${t.account} → ${t.toAccount}` : `${t.category} (${t.account})`} {t.description}
                </span>
                <span>
                  {t.type === "INCOME" ? "+" : t.type === "EXPENSE" ? "−" : ""}
                  {rupiah(t.amount)}
                </span>
                <button
                  aria-label="Delete transaction"
                  onClick={() => window.confirm("Delete this transaction?") && change(() => remove(`/finance/transactions/${t.id}`))}
                >
                  ×
                </button>
              </div>
            ))}
          </section>
        </>
      )}
    </main>
  );
}
