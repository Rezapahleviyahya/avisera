"use client";

import { FormEvent, useCallback, useEffect, useState } from "react";
import { PageHeader } from "@/components/nav";
import { EnhanceButton } from "@/components/enhance-button";
import { Note, NoteInput, getJson, remove, sendJson } from "@/lib/api";

const field = "rounded border border-zinc-500/40 bg-transparent p-2";
const EMPTY: NoteInput = { content: "", remindDate: null, remindTime: null, journalDate: null };

const toInput = (note?: Note): NoteInput =>
  note
    ? {
        content: note.content,
        remindDate: note.remindDate,
        remindTime: note.remindTime,
        journalDate: note.journalDate,
      }
    : EMPTY;

/** Today in Asia/Jakarta as YYYY-MM-DD. */
const today = () => new Intl.DateTimeFormat("en-CA", { timeZone: "Asia/Jakarta" }).format(new Date());

export function Notes() {
  const [notes, setNotes] = useState<Note[]>([]);
  const [search, setSearch] = useState("");
  const [journalOnly, setJournalOnly] = useState(false);
  const [editing, setEditing] = useState<number>(); // undefined means a new note
  const [draft, setDraft] = useState<NoteInput>(EMPTY);
  const [error, setError] = useState<string>();

  const fail = useCallback((e: unknown) => setError(e instanceof Error ? e.message : String(e)), []);
  const load = useCallback(() => getJson<Note[]>("/notes").then(setNotes).catch(fail), [fail]);

  useEffect(() => {
    getJson<Note[]>("/notes")
      .then((all) => {
        setNotes(all);
        // The calendar links here as /notes?note=<id>.
        const linked = all.find((n) => n.id === Number(new URLSearchParams(window.location.search).get("note")));
        if (linked) {
          setEditing(linked.id);
          setDraft(toInput(linked));
        }
      })
      .catch(fail);
  }, [fail]);

  const change = (part: Partial<NoteInput>) => setDraft((d) => ({ ...d, ...part }));

  /** False when the user wants to keep unsaved changes. */
  function mayLeave() {
    const saved = toInput(notes.find((n) => n.id === editing));
    const dirty = editing === undefined ? draft.content !== "" : JSON.stringify(draft) !== JSON.stringify(saved);
    return !dirty || window.confirm("Discard your unsaved changes?");
  }

  function edit(note?: Note) {
    if (!mayLeave()) return;
    setEditing(note?.id);
    setDraft(toInput(note));
    window.scrollTo({ top: 0, behavior: "smooth" });
  }

  function journal() {
    const date = today();
    const existing = notes.find((n) => n.journalDate === date);
    if (existing) return edit(existing);
    if (!mayLeave()) return;
    setEditing(undefined);
    setDraft({ ...EMPTY, content: `Journal ${date}\n\n`, journalDate: date });
  }

  async function save(event: FormEvent) {
    event.preventDefault();
    setError(undefined);
    try {
      if (editing === undefined) await sendJson("POST", "/notes", draft);
      else await sendJson("PUT", `/notes/${editing}`, draft);
      setEditing(undefined);
      setDraft(EMPTY);
      await load();
    } catch (e) {
      fail(e);
    }
  }

  async function destroy(note: Note) {
    if (!window.confirm("Delete this note?")) return;
    try {
      await remove(`/notes/${note.id}`);
      if (note.id === editing) {
        setEditing(undefined);
        setDraft(EMPTY);
      }
      await load();
    } catch (e) {
      fail(e);
    }
  }

  const shown = notes
    .filter((n) => !journalOnly || n.journalDate)
    .filter((n) => n.content.toLowerCase().includes(search.toLowerCase()));
  if (journalOnly) shown.sort((a, b) => b.journalDate!.localeCompare(a.journalDate!));

  return (
    <main className="mx-auto max-w-3xl space-y-4 p-4">
      <PageHeader title="Notes" />
      {error && <p role="alert" className="text-red-500">{error}</p>}
      <button type="button" className={field} onClick={journal}>
        Today&apos;s journal
      </button>
      <form onSubmit={save} className="space-y-2">
        <textarea
          aria-label="Note"
          className={`${field} h-48 w-full`}
          required
          maxLength={50000}
          placeholder="Write a note. The first line is its title."
          value={draft.content}
          onChange={(e) => change({ content: e.target.value })}
        />
        <EnhanceButton text={draft.content} onAccept={(content) => change({ content })} />
        <div className="flex flex-wrap items-center gap-2">
          <span className="text-sm">Reminder date (optional)</span>
          <input
            aria-label="Reminder date"
            type="date"
            className={field}
            value={draft.remindDate ?? ""}
            onChange={(e) =>
              change({ remindDate: e.target.value || null, remindTime: e.target.value ? draft.remindTime : null })
            }
          />
          <input
            aria-label="Reminder time"
            type="time"
            className={field}
            disabled={!draft.remindDate}
            value={draft.remindTime ?? ""}
            onChange={(e) => change({ remindTime: e.target.value || null })}
          />
        </div>
        <div className="flex gap-2">
          <button className={`${field} px-4`}>{editing === undefined ? "Add note" : "Update note"}</button>
          {editing !== undefined && (
            <button type="button" className={field} onClick={() => edit()}>
              Cancel
            </button>
          )}
        </div>
      </form>
      <label className="flex items-center gap-2 text-sm">
        <input type="checkbox" checked={journalOnly} onChange={(e) => setJournalOnly(e.target.checked)} />
        Journal entries only
      </label>
      <input
        aria-label="Search notes"
        className={`${field} w-full`}
        placeholder="Search"
        value={search}
        onChange={(e) => setSearch(e.target.value)}
      />
      {shown.map((n) => (
        <div key={n.id} className={`flex gap-2 rounded border border-zinc-500/30 p-2 ${n.id === editing ? "bg-zinc-500/20" : ""}`}>
          <button className="min-w-0 flex-1 text-left" onClick={() => edit(n)}>
            <span className="block truncate font-semibold">{n.content.split("\n")[0]}</span>
            <span className="block truncate text-sm opacity-60">{n.content.split("\n").slice(1).join(" ")}</span>
          </button>
          {n.remindDate && <span className="text-sm">⏰ {n.remindDate}</span>}
          <button className="px-2 underline" onClick={() => edit(n)}>
            Edit
          </button>
          <button className="px-2 underline" onClick={() => destroy(n)}>
            Delete
          </button>
        </div>
      ))}
      {shown.length === 0 && <p className="opacity-60">No notes.</p>}
    </main>
  );
}
