"use client";

import Link from "next/link";
import { useCallback, useEffect, useState } from "react";
import { PageHeader } from "@/components/nav";
import { CalendarEvent, MonthView, getJson, remove } from "@/lib/api";
import { EventForm } from "./event-form";

const WEEKDAYS = ["Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"];

/** Month arithmetic in UTC so the browser's timezone cannot shift a date. */
function layout(month: string) {
  const [year, number] = month.split("-").map(Number);
  const blanks = (new Date(Date.UTC(year, number - 1, 1)).getUTCDay() + 6) % 7;
  const length = new Date(Date.UTC(year, number, 0)).getUTCDate();
  const days = Array.from({ length }, (_, i) => `${month}-${String(i + 1).padStart(2, "0")}`);
  return { blanks, days };
}

function shift(month: string, by: number) {
  const [year, number] = month.split("-").map(Number);
  return new Date(Date.UTC(year, number - 1 + by, 1)).toISOString().slice(0, 7);
}

export function Calendar() {
  const [month, setMonth] = useState(""); // empty means the current month
  const [view, setView] = useState<MonthView>();
  const [selected, setSelected] = useState<string>();
  const [editing, setEditing] = useState<CalendarEvent>();
  const [error, setError] = useState<string>();

  const load = useCallback(
    () =>
      getJson<MonthView>(`/events${month ? `?month=${month}` : ""}`)
        .then((v) => {
          setView(v);
          setError(undefined);
        })
        .catch((e: Error) => setError(e.message)),
    [month],
  );

  useEffect(() => {
    load();
  }, [load]);

  function go(target: string) {
    setMonth(target);
    setSelected(undefined);
    setEditing(undefined);
  }

  async function destroy(event: CalendarEvent) {
    if (!window.confirm(`Delete "${event.title}"?`)) return;
    try {
      await remove(`/events/${event.id}`);
      setEditing(undefined);
      await load();
    } catch (e) {
      setError(e instanceof Error ? e.message : String(e));
    }
  }

  const grid = view && layout(view.month);
  // Today when it is in the shown month, otherwise the first day.
  const day = selected ?? (view && (view.today.startsWith(view.month) ? view.today : `${view.month}-01`));
  const ofDay = (date: string) => view?.events.filter((e) => e.date === date) ?? [];

  return (
    <main className="mx-auto max-w-4xl space-y-4 p-4">
      <PageHeader title="Calendar" />
      {error && <p role="alert" className="text-red-500">{error}</p>}
      {view && grid && day && (
        <>
          <div className="flex items-center gap-3">
            <button aria-label="Previous month" className="rounded border px-3 py-1" onClick={() => go(shift(view.month, -1))}>
              ‹
            </button>
            <h2 className="font-semibold">{view.month}</h2>
            <button aria-label="Next month" className="rounded border px-3 py-1" onClick={() => go(shift(view.month, 1))}>
              ›
            </button>
            <button className="rounded border px-3 py-1" onClick={() => go("")}>
              Today
            </button>
          </div>
          <div className="grid grid-cols-7 gap-1">
            {WEEKDAYS.map((w) => (
              <div key={w} className="text-center text-sm opacity-60">
                {w}
              </div>
            ))}
            {Array.from({ length: grid.blanks }, (_, i) => (
              <div key={i} />
            ))}
            {grid.days.map((date) => (
              <button
                key={date}
                aria-label={date}
                aria-pressed={date === day}
                onClick={() => {
                  setSelected(date);
                  setEditing(undefined);
                }}
                className={`flex h-20 min-w-0 flex-col items-stretch overflow-hidden rounded border p-1 text-left text-xs ${
                  date === day ? "border-blue-500 bg-blue-500/10" : "border-zinc-500/30"
                }`}
              >
                <span className={date === view.today ? "font-bold text-blue-500" : ""}>{Number(date.slice(8))}</span>
                {ofDay(date).map((e) => (
                  <span key={`${e.noteId ? "note" : "event"}-${e.id}`} className="truncate">
                    {e.noteId && "⏰ "}
                    {e.time} {e.title}
                  </span>
                ))}
              </button>
            ))}
          </div>
          <section className="space-y-2">
            <h2 className="font-semibold">{day}</h2>
            {ofDay(day).map((e) => (
              <div key={`${e.noteId ? "note" : "event"}-${e.id}`} className="flex gap-2 border-b border-zinc-500/20 py-1">
                <span className="w-16">{e.time ?? "All day"}</span>
                <div className="min-w-0 flex-1 break-words">
                  {e.title}
                  {e.description && <p className="whitespace-pre-wrap text-sm opacity-70">{e.description}</p>}
                </div>
                {e.noteId ? (
                  <Link className="underline" href={`/notes?note=${e.noteId}`}>
                    Open note
                  </Link>
                ) : (
                  <>
                    <button className="underline" onClick={() => setEditing(e)}>
                      Edit
                    </button>
                    <button className="underline" aria-label={`Delete ${e.title}`} onClick={() => destroy(e)}>
                      Delete
                    </button>
                  </>
                )}
              </div>
            ))}
            <EventForm
              key={editing ? `edit-${editing.id}` : `new-${day}`}
              id={editing?.id}
              initial={
                editing
                  ? { title: editing.title, date: editing.date, time: editing.time, description: editing.description }
                  : { title: "", date: day, time: null, description: "" }
              }
              onSaved={() => {
                setEditing(undefined);
                load();
              }}
              onCancel={editing && (() => setEditing(undefined))}
            />
          </section>
        </>
      )}
    </main>
  );
}
