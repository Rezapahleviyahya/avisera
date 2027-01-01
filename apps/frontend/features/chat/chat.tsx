"use client";

import { FormEvent, useCallback, useEffect, useState } from "react";
import ReactMarkdown from "react-markdown";
import remarkGfm from "remark-gfm";
import { Conversation, Memory, Message, EventInput, Proposal, Providers, getJson, remove, streamChat } from "@/lib/api";
import { EventForm } from "@/features/calendar/event-form";
import { TransactionForm } from "@/features/finance/transaction-form";

const EXAMPLES = [
  "/money lunch 35k",
  "/schedule study AWS tomorrow 8pm",
  "/note Idea for a new tank unit",
  "/remember I use Unity 6 for my game",
];

const MARKDOWN = {
  a: ({ href, children }: React.ComponentProps<"a">) => (
    <a href={href} target="_blank" rel="noopener noreferrer">
      {children}
    </a>
  ),
};

export function Chat() {
  const [conversations, setConversations] = useState<Conversation[]>([]);
  const [conversationId, setConversationId] = useState<string>();
  const [memories, setMemories] = useState<Memory[]>([]);
  const [proposal, setProposal] = useState<Proposal>();
  const [eventProposal, setEventProposal] = useState<EventInput>();
  const [messages, setMessages] = useState<Message[]>([]);
  const [providers, setProviders] = useState<Providers>();
  const [choice, setChoice] = useState<string>(); // "provider/model"
  const [projects, setProjects] = useState<string[]>([]);
  const [project, setProject] = useState(""); // empty means no file access
  const [activity, setActivity] = useState<string[]>([]);
  const [showHistory, setShowHistory] = useState(false); // narrow screens only
  const [input, setInput] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string>();

  const fail = useCallback((e: unknown) => setError(e instanceof Error ? e.message : String(e)), []);

  useEffect(() => {
    getJson<Conversation[]>("/conversations").then(setConversations).catch(fail);
    getJson<Memory[]>("/memories").then(setMemories).catch(fail);
    getJson<string[]>("/projects")
      .then((names) => {
        setProjects(names);
        const saved = localStorage.getItem("avisera.project") ?? "";
        if (saved === "*" || names.includes(saved)) setProject(saved);
      })
      .catch(fail);
    getJson<Providers>("/providers").then(setProviders).catch(fail);
  }, [fail]);

  const defaultProvider = providers?.available.find((p) => p.id === providers.default);
  const selected = choice ?? (defaultProvider && `${defaultProvider.id}/${defaultProvider.models[0]}`);

  async function open(id?: string) {
    setActivity([]);
    setShowHistory(false);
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
    setActivity([]);
    setMessages((m) => [...m, { role: "USER", content: text }, { role: "ASSISTANT", content: "" }]);
    try {
      let finished = false;
      // Model names may contain "/", provider ids do not.
      const [provider, ...rest] = selected?.split("/") ?? [];
      const model = rest.join("/") || undefined;
      for await (const e of streamChat({ message: text, conversationId, provider, model, project: project || undefined })) {
        if (e.event === "conversation") setConversationId(e.data.id);
        if (e.event === "activity") setActivity((a) => [...a, e.data.text]);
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
      <aside
        className={`${showHistory ? "block w-full" : "hidden"} shrink-0 overflow-y-auto border-r border-line bg-surface/60 p-3 lg:block lg:w-64`}
      >
        <button className="btn btn-primary mb-4 w-full" disabled={busy} onClick={() => open()}>
          New chat
        </button>
        <h2 className="mb-1 px-2 text-sm font-semibold text-muted">Conversations</h2>
        {conversations.length === 0 && <p className="px-2 text-sm text-muted">No conversations yet.</p>}
        {conversations.map((c) => (
          <div key={c.id} className={`flex items-center rounded-md hover:bg-soft ${c.id === conversationId ? "bg-soft" : ""}`}>
            <button className="min-w-0 flex-1 truncate px-2 py-2 text-left text-sm" disabled={busy} onClick={() => open(c.id)}>
              {c.title}
            </button>
            <button aria-label={`Delete chat ${c.title}`} className="link text-muted" disabled={busy} onClick={() => removeChat(c)}>
              ×
            </button>
          </div>
        ))}
        <h2 className="mt-5 mb-1 border-t border-line px-2 pt-4 text-sm font-semibold text-muted">Memory</h2>
        {memories.length === 0 && <p className="px-2 text-sm text-muted">Type /remember to save something.</p>}
        {memories.map((m) => (
          <div key={m.id} className="flex items-start px-2 py-1 text-sm">
            <details className="min-w-0 flex-1">
              <summary className="truncate">
                {m.localOnly ? "(local) " : ""}
                {m.content.slice(0, 80)}
              </summary>
              <p className="mt-1 whitespace-pre-wrap break-words text-muted">{m.content}</p>
            </details>
            <button aria-label="Delete memory" className="link text-muted" onClick={() => forget(m.id)}>
              ×
            </button>
          </div>
        ))}
      </aside>

      <main className={`${showHistory ? "hidden lg:flex" : "flex"} min-w-0 flex-1 flex-col`}>
        <div className="flex flex-wrap items-center gap-2 border-b border-line px-4 py-2">
          <button className="btn lg:hidden" onClick={() => setShowHistory(true)}>
            History
          </button>
          <h1 className="min-w-0 flex-1 truncate text-lg font-semibold">
            {conversations.find((c) => c.id === conversationId)?.title ?? "New conversation"}
          </h1>
          <select
            aria-label="Project the assistant can read"
            className="field max-w-40"
            disabled={busy}
            value={project}
            onChange={(e) => {
              setProject(e.target.value);
              localStorage.setItem("avisera.project", e.target.value);
            }}
          >
            <option value="">No file access</option>
            <option value="*">All projects</option>
            {projects.map((p) => (
              <option key={p}>{p}</option>
            ))}
          </select>
          {providers && (
            <select aria-label="Model" className="field max-w-48" value={selected} onChange={(e) => setChoice(e.target.value)}>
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
        </div>

        <div className="flex-1 overflow-y-auto px-4">
          <div className="mx-auto max-w-3xl space-y-4 py-6">
            {messages.length === 0 && (
              <div className="pt-10 text-center">
                <h2 className="text-3xl font-semibold">How can I help?</h2>
                <p className="mt-2 text-sm text-muted">Ask anything, or start with one of these.</p>
                <div className="mt-6 flex flex-wrap justify-center gap-2">
                  {EXAMPLES.map((example) => (
                    <button key={example} className="btn" onClick={() => setInput(example)}>
                      {example}
                    </button>
                  ))}
                </div>
              </div>
            )}
            {messages.map((m, i) => (
              <div key={i} className={m.role === "USER" ? "flex justify-end" : ""}>
                <div
                  className={`break-words rounded-lg px-4 py-3 leading-relaxed ${
                    m.role === "USER" ? "max-w-[85%] whitespace-pre-wrap bg-soft" : "markdown border border-line bg-surface"
                  }`}
                >
                  {m.role === "USER" || !m.content ? (
                    m.content || "…"
                  ) : (
                    // Images are dropped: a reply must not make the browser call a remote address.
                    <ReactMarkdown remarkPlugins={[remarkGfm]} disallowedElements={["img"]} components={MARKDOWN}>
                      {m.content}
                    </ReactMarkdown>
                  )}
                </div>
              </div>
            ))}
            {activity.length > 0 && (
              <details open={busy} className="text-sm text-muted">
                <summary>Looked at the project ({activity.length} steps)</summary>
                <ul className="mt-1 pl-4">
                  {activity.map((step, i) => (
                    <li key={i} className="break-words">
                      {step}
                    </li>
                  ))}
                </ul>
              </details>
            )}
            {proposal && (
              <div className="card">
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
              </div>
            )}
            {eventProposal && (
              <div className="card">
                <EventForm
                  key={JSON.stringify(eventProposal)}
                  initial={eventProposal}
                  onSaved={() => {
                    setEventProposal(undefined);
                    setMessages((m) => [...m, { role: "ASSISTANT", content: "Saved to Calendar." }]);
                  }}
                  onCancel={() => setEventProposal(undefined)}
                />
              </div>
            )}
          </div>
        </div>

        <div className="mx-auto w-full max-w-3xl px-4 pb-4">
          {project && selected && !selected.startsWith("ollama/") && (
            <p className="mb-2 text-xs text-muted">Files read from {project === "*" ? "your projects" : project} are sent to {selected.split("/")[0]}.</p>
          )}
          {error && <p role="alert" className="alert mb-2">{error}</p>}
          <form onSubmit={send} className="flex gap-2">
            <input
              aria-label="Message"
              className="field min-w-0 flex-1 py-3"
              maxLength={16000}
              placeholder="Message Avisera"
              value={input}
              onChange={(e) => setInput(e.target.value)}
            />
            <button className="btn btn-primary" disabled={busy}>
              Send
            </button>
          </form>
        </div>
      </main>
    </div>
  );
}
