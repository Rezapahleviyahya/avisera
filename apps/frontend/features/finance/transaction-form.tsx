"use client";

import { FormEvent, useState } from "react";
import { Account, NewTransaction, sendJson } from "@/lib/api";

export const CATEGORIES = {
  EXPENSE: ["FOOD", "TRANSPORT", "BILLS", "SHOPPING", "HEALTH", "ENTERTAINMENT", "EDUCATION", "OTHER"],
  INCOME: ["SALARY", "BUSINESS", "OTHER_INCOME"],
  TRANSFER: ["TRANSFER"],
};

export const rupiah = (value: number) => `Rp${value.toLocaleString("id-ID")}`;

export const field = "rounded border border-zinc-500/40 bg-transparent p-2";

/** Used to enter a transaction by hand and to confirm one proposed from "/money". */
export function TransactionForm(props: {
  initial: NewTransaction;
  accounts: Account[];
  onSaved: () => void;
  onCancel?: () => void;
}) {
  const [value, setValue] = useState(props.initial);
  const [error, setError] = useState<string>();
  const [saving, setSaving] = useState(false);
  const set = (change: Partial<NewTransaction>) => setValue((v) => ({ ...v, ...change }));
  const accountId = value.accountId || props.accounts[0]?.id || 0;

  async function save(event: FormEvent) {
    event.preventDefault();
    setSaving(true);
    setError(undefined);
    try {
      await sendJson("POST", "/finance/transactions", { ...value, accountId });
      set({ amount: 0, description: "" });
      props.onSaved();
    } catch (e) {
      setError(e instanceof Error ? e.message : String(e));
    } finally {
      setSaving(false);
    }
  }

  const accountOptions = props.accounts.map((a) => (
    <option key={a.id} value={a.id}>
      {a.name}
    </option>
  ));

  return (
    <form onSubmit={save} className="flex flex-wrap gap-2">
      <select
        aria-label="Type"
        className={field}
        value={value.type}
        onChange={(e) => {
          const type = e.target.value as NewTransaction["type"];
          set({ type, category: CATEGORIES[type][0], toAccountId: null });
        }}
      >
        <option value="EXPENSE">Expense</option>
        <option value="INCOME">Income</option>
        <option value="TRANSFER">Transfer</option>
      </select>
      <input
        aria-label="Amount in rupiah"
        className={`${field} w-36`}
        type="number"
        min={1}
        required
        placeholder="Amount"
        value={value.amount || ""}
        onChange={(e) => set({ amount: Number(e.target.value) })}
      />
      {value.type !== "TRANSFER" && (
        <select aria-label="Category" className={field} value={value.category} onChange={(e) => set({ category: e.target.value })}>
          {CATEGORIES[value.type].map((c) => (
            <option key={c}>{c}</option>
          ))}
        </select>
      )}
      <select aria-label="Account" className={field} value={accountId} onChange={(e) => set({ accountId: Number(e.target.value) })}>
        {accountOptions}
      </select>
      {value.type === "TRANSFER" && (
        <select
          aria-label="To account"
          className={field}
          required
          value={value.toAccountId ?? ""}
          onChange={(e) => set({ toAccountId: Number(e.target.value) })}
        >
          <option value="" disabled>
            To account
          </option>
          {accountOptions}
        </select>
      )}
      <input
        aria-label="Date"
        className={field}
        type="date"
        required
        value={value.date}
        onChange={(e) => set({ date: e.target.value })}
      />
      <input
        aria-label="Description"
        className={`${field} min-w-40 flex-1`}
        maxLength={200}
        placeholder="Description"
        value={value.description}
        onChange={(e) => set({ description: e.target.value })}
      />
      <button className={`${field} px-4`} disabled={saving}>
        Save
      </button>
      {props.onCancel && (
        <button type="button" className={field} onClick={props.onCancel}>
          Discard
        </button>
      )}
      {error && <p role="alert" className="w-full text-red-500">{error}</p>}
    </form>
  );
}
