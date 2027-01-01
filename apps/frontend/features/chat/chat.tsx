"use client";

import Link from "next/link";
import { FormEvent, useCallback, useEffect, useState } from "react";
import { Conversation, Memory, Message, EventInput, Proposal, Providers, getJson, remove, streamChat } from "@/lib/api";
import { PAGES } from "@/components/nav";
import { EventForm } from "@/features/calendar/event-form";
import { TransactionForm } from "@/features/finance/transaction-form";

export function Chat() {
  const [conversations, setConversations] = useState<Conversation[]>([]);
  const [conversationId, setConversationId] = useState<string>();
  const [memories, setMemories] = useState<Memory[]>([]);
  const [proposal, setProposal] = useState<Proposal>();
  const [eventProposal, setEventProposal] = useState<EventInput>();
  const [messages, setMessages] = useState<Message[]>([]);
  const [providers, setProviders] = useState<Providers>();
  const [choice, setChoice] = useState<string>(); // "provider/model"
  const [input, setInput] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string>();

  const fail = useCallback((e: unknown) => setError(e instanceof Error ? e.message : String(e)), []);

  useEffect(() => {
    getJson<Conversation[]>("/conversations").then(setConversations).catch(fail);
    getJson<Memory[]>("/memories").then(setMemories).catch(fail);
    getJson<Providers>("/providers").then(setProviders).catch(fail);
  }, [fail]);

  const defaultProvider = providers?.available.find((p) => p.id === providers.default);
  const selected = choice ?? (defaultProvider && `${defaultProvider.id}/${defaultProvider.models[0]}`);

  async function open(id?: string) {
    setError(undefined);
    setProposal(undefined);
    setEventProposal(undefined);
    try {
      setMessages(id ? await getJson<Message[]>(`/conversations/${id}/messages`) : []);
      setConversationId(id);
    } catch (e) {
      fail(e);
    }
  }

  async function send(event: FormEvent) {
    event.preventDefault();
    const text = input.trim();
    if (!text || busy) return;
    setBusy(true);
    setError(undefined);
    setProposal(undefined);
    setEventProposal(undefined);
    setInput("");
    setMessages((m) => [...m, { role: "USER", content: text }, { role: "ASSISTANT", content: "" }]);
    try {
      let finished = false;
      // Model names may contain "/", provider ids do not.
      const [provider, ...rest] = selected?.split("/") ?? [];
      const model = rest.join("/") || undefined;
      for await (const e of streamChat({ message: text, conversationId, provider, model })) {
        if (e.event === "conversation") setConversationId(e.data.id);
        if (e.event === "delta") {
          setMessages((m) => [
            ...m.slice(0, -1),
            { role: "ASSISTANT", content: m[m.length - 1].content + e.data.text },
          ]);
        }
        if (e.event === "proposal") {
          setProposal(e.data);
          setMessages((m) => [...m.slice(0, -1), { role: "ASSISTANT", content: "Check this entry, then save it." }]);
        }
        if (e.event === "eventProposal") {
          setEventProposal(e.data);
          setMessages((m) => [...m.slice(0, -1), { role: "ASSISTANT", content: "Check this event, then save it." }]);
        }
        if (e.event === "error") throw new Error(e.data.message);
        if (e.event === "done") finished = true;
      }
      if (!finished) throw new Error("The reply was cut off.");
    } catch (e) {
      fail(e);
    } finally {
      setBusy(false);
      getJson<Conversation[]>("/conversations").then(setConversations).catch(fail);
      getJson<Memory[]>("/memories").then(setMemories).catch(fail);
    }
  }

  async function removeChat(chat: Conversation) {
    if (!window.confirm(`Delete the chat "${chat.title}"? Saved memories are kept.`)) return;
    try {
      await remove(`/conversations/${chat.id}`);
      setConversations((all) => all.filter((c) => c.id !== chat.id));
      if (chat.id === conversationId) await open();
    } catch (e) {
      fail(e);
    }
  }

  async function forget(id: number) {
    if (!window.confirm("Delete this memory?")) return;
    try {
      await remove(`/memories/${id}`);
      setMemories((all) => all.filter((m) => m.id !== id));
    } catch (e) {
      fail(e);
    }
  }

  return (
    <div className="flex h-full">
      <nav className="hidden w-64 shrink-0 overflow-y-auto border-r border-zinc-500/30 p-3 sm:block">
        <button className="mb-3 w-full rounded border p-2" disabled={busy} onClick={() => open()}>
          New chat
        </button>
        {PAGES.map((p) => (
          <Link key={p.href} href={p.href} className="mb-1 block underline">
            {p.label}
          </Link>
        ))}
        {conversations.map((c) => (
          <div key={c.id} className={`flex items-center rounded ${c.id === conversationId ? "bg-zinc-500/20" : ""}`}>
            <button className="min-w-0 flex-1 truncate p-2 text-left" disabled={busy} onClick={() => open(c.id)}>
              {c.title}
            </button>
            <button aria-label={`Delete chat ${c.title}`} className="px-2" disabled={busy} onClick={() => removeChat(c)}>
              ×
            </button>
          </div>
        ))}
        <h2 className="mt-4 mb-1 border-t border-zinc-500/30 pt-3 font-semibold">Memory</h2>
        {memories.length === 0 && <p className="text-sm opacity-60">Type /remember to save something.</p>}
        {memories.map((m) => (
          <div key={m.id} className="flex items-start gap-2 p-2 text-sm">
            <details className="min-w-0 flex-1">
              <summary className="truncate">
                {m.localOnly ? "(local) " : ""}
                {m.content.slice(0, 80)}
              </summary>
              <p className="whitespace-pre-wrap break-words">{m.content}</p>
            </details>
            <button aria-label="Delete memory" onClick={() => forget(m.id)}>
              ×
            </button>
          </div>
        ))}
      </nav>
      <main className="mx-auto flex min-w-0 max-w-3xl flex-1 flex-col gap-3 p-4">
        <div className="flex-1 space-y-3 overflow-y-auto">
          {messages.map((m, i) => (
            <div
              key={i}
              className={`whitespace-pre-wrap break-words rounded-lg p-3 ${m.role === "USER" ? "ml-12 bg-blue-500/15" : "mr-12 bg-zinc-500/15"}`}
            >
              {m.content || "…"}
            </div>
          ))}
          {proposal && (
            <TransactionForm
              key={JSON.stringify(proposal.transaction)}
              initial={proposal.transaction}
              accounts={proposal.accounts}
              onSaved={() => {
                setProposal(undefined);
                setMessages((m) => [...m, { role: "ASSISTANT", content: "Saved." }]);
              }}
              onCancel={() => setProposal(undefined)}
            />
          )}
          {eventProposal && (
            <EventForm
              key={JSON.stringify(eventProposal)}
              initial={eventProposal}
              onSaved={() => {
                setEventProposal(undefined);
                setMessages((m) => [...m, { role: "ASSISTANT", content: "Saved to Calendar." }]);
              }}
              onCancel={() => setEventProposal(undefined)}
            />
          )}
        </div>
        {error && <p role="alert" className="text-red-500">{error}</p>}
        <form onSubmit={send} className="flex gap-2">
          {providers && (
            <select
              aria-label="Model"
              className="max-w-48 rounded border bg-transparent p-2"
              value={selected}
              onChange={(e) => setChoice(e.target.value)}
            >
              {providers.available.map((p) => (
                <optgroup key={p.id} label={p.id}>
                  {p.models.map((m) => (
                    <option key={m} value={`${p.id}/${m}`}>
                      {m}
                    </option>
                  ))}
                </optgroup>
              ))}
            </select>
          )}
          <input
            aria-label="Message"
            className="min-w-0 flex-1 rounded border bg-transparent p-2"
            maxLength={16000}
            placeholder="Message Avisera, or /remember …"
            value={input}
            onChange={(e) => setInput(e.target.value)}
          />
          <button className="rounded border px-4" disabled={busy}>
            Send
          </button>
        </form>
      </main>
    </div>
  );
}
