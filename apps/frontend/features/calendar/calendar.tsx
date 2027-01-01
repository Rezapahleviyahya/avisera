"use client";

import Link from "next/link";
import { useCallback, useEffect, useState } from "react";
import { Page } from "@/components/nav";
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
    const what = event.repeat === "NONE" ? `"${event.title}"` : `every repeat of "${event.title}", past ones included`;
    if (!window.confirm(`Delete ${what}?`)) return;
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
    <Page title="Calendar" subtitle="Events and note reminders, Asia/Jakarta time.">
      {error && <p role="alert" className="alert">{error}</p>}
      {view && grid && day && (
        <>
          <div className="flex items-center gap-2">
            <h2 className="flex-1 text-2xl font-semibold">
              {new Date(`${view.month}-01T00:00:00Z`).toLocaleDateString("en-GB", { month: "long", year: "numeric", timeZone: "UTC" })}
            </h2>
            <button aria-label="Previous month" className="btn" onClick={() => go(shift(view.month, -1))}>
              ‹
            </button>
            <button className="btn" onClick={() => go("")}>
              Today
            </button>
            <button aria-label="Next month" className="btn" onClick={() => go(shift(view.month, 1))}>
              ›
            </button>
          </div>
          <div className="grid grid-cols-7 gap-px overflow-hidden rounded-lg border border-line bg-line">
            {WEEKDAYS.map((w) => (
              <div key={w} className="bg-surface py-2 text-center text-xs font-semibold text-muted uppercase">
                {w}
              </div>
            ))}
            {Array.from({ length: grid.blanks }, (_, i) => (
              <div key={i} className="bg-paper" />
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
                className={`flex h-24 min-w-0 flex-col items-stretch gap-0.5 overflow-hidden p-1.5 text-left text-xs ${
                  date === day ? "bg-soft ring-2 ring-accent ring-inset" : "bg-surface hover:bg-soft"
                }`}
              >
                <span
                  className={`flex size-6 items-center justify-center rounded-full ${date === view.today ? "bg-accent font-bold text-on-accent" : ""}`}
                >
                  {Number(date.slice(8))}
                </span>
                {ofDay(date).map((e) => (
                  <span key={`${e.noteId ? "note" : "event"}-${e.id}`} className="truncate rounded bg-accent/10 px-1 text-accent">
                    {e.noteId && "⏰ "}
                    {e.repeat !== "NONE" && "↻ "}
                    {e.time} {e.title}
                  </span>
                ))}
              </button>
            ))}
            {/* Fills the last week so the grid lines do not show through. */}
            {Array.from({ length: (7 - ((grid.blanks + grid.days.length) % 7)) % 7 }, (_, i) => (
              <div key={`after-${i}`} className="bg-paper" />
            ))}
          </div>
          <section className="card space-y-3">
            <h2 className="card-title">{day}</h2>
            {ofDay(day).length === 0 && <p className="text-sm text-muted">Nothing scheduled.</p>}
            <div className="divide-y divide-line">
              {ofDay(day).map((e) => (
                <div key={`${e.noteId ? "note" : "event"}-${e.id}`} className="flex items-start gap-3 py-2">
                  <span className="w-16 shrink-0 text-sm text-muted tabular-nums">{e.time ?? "All day"}</span>
                  <div className="min-w-0 flex-1 break-words">
                    {e.title}
                    {e.repeat !== "NONE" && (
                      <span className="ml-2 text-xs text-muted">
                        ↻ {e.repeat.toLowerCase()}
                        {e.repeatUntil && ` until ${e.repeatUntil}`}
                      </span>
                    )}
                    {e.description && <p className="whitespace-pre-wrap text-sm text-muted">{e.description}</p>}
                  </div>
                  {e.noteId ? (
                    <Link className="link" href={`/notes?note=${e.noteId}`}>
                      Open note
                    </Link>
                  ) : (
                    <>
                      <button className="link" onClick={() => setEditing(e)}>
                        Edit
                      </button>
                      <button className="link link-danger" aria-label={`Delete ${e.title}`} onClick={() => destroy(e)}>
                        Delete
                      </button>
                    </>
                  )}
                </div>
              ))}
            </div>
            <div className="border-t border-line pt-3">
              {editing && editing.repeat !== "NONE" && (
                <p className="mb-2 text-sm text-muted">Changes apply to the whole series. The date is its first day.</p>
              )}
              <EventForm
                key={editing ? `edit-${editing.id}` : `new-${day}`}
                id={editing?.id}
                initial={
                  editing
                    ? {
                        title: editing.title,
                        date: editing.startDate, // editing changes the whole series
                        time: editing.time,
                        description: editing.description,
                        repeat: editing.repeat,
                        repeatDays: editing.repeatDays,
                        repeatUntil: editing.repeatUntil,
                      }
                    : { title: "", date: day, time: null, description: "", repeat: "NONE", repeatDays: [], repeatUntil: null }
                }
                onSaved={() => {
                  setEditing(undefined);
                  load();
                }}
                onCancel={editing && (() => setEditing(undefined))}
              />
            </div>
          </section>
        </>
      )}
    </Page>
  );
}
