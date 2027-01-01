"use client";

import { EventInput } from "@/lib/api";

const WEEKDAYS = ["Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"];
const pad = (n: number) => String(n).padStart(2, "0");

/** The value that stands for the event's own date, so a new series starts with it selected. */
function dayOf(repeat: EventInput["repeat"], date: string) {
  const [year, month, day] = date.split("-").map(Number);
  if (repeat === "WEEKLY") return [((new Date(Date.UTC(year, month - 1, day)).getUTCDay() + 6) % 7) + 1];
  if (repeat === "MONTHLY") return [day];
  if (repeat === "YEARLY") return [month * 100 + day];
  return [];
}

export function RepeatFields({ value, onChange }: { value: EventInput; onChange: (change: Partial<EventInput>) => void }) {
  const days = value.repeatDays;
  const toggle = (day: number) =>
    onChange({ repeatDays: days.includes(day) ? days.filter((d) => d !== day) : [...days, day].sort((a, b) => a - b) });
  const choice = (day: number, label: string | number) => (
    <button
      key={day}
      type="button"
      aria-pressed={days.includes(day)}
      className={`btn px-0 ${days.includes(day) ? "btn-primary" : ""}`}
      onClick={() => toggle(day)}
    >
      {label}
    </button>
  );

  return (
    <div className="w-full space-y-2">
      <div className="flex flex-wrap items-center gap-2">
        <select
          aria-label="Repeat"
          className="field"
          value={value.repeat}
          onChange={(e) => {
            const repeat = e.target.value as EventInput["repeat"];
            onChange({ repeat, repeatDays: dayOf(repeat, value.date), repeatUntil: null });
          }}
        >
          <option value="NONE">Does not repeat</option>
          <option value="DAILY">Every day</option>
          <option value="WEEKLY">Every week on…</option>
          <option value="MONTHLY">Every month on…</option>
          <option value="YEARLY">Every year on…</option>
        </select>
        {value.repeat !== "NONE" && (
          <label className="flex items-center gap-2 text-sm text-muted">
            Until (optional)
            <input
              type="date"
              className="field"
              min={value.date}
              value={value.repeatUntil ?? ""}
              onChange={(e) => onChange({ repeatUntil: e.target.value || null })}
            />
          </label>
        )}
      </div>
      {value.repeat === "WEEKLY" && (
        <div className="grid max-w-md grid-cols-7 gap-1">{WEEKDAYS.map((name, i) => choice(i + 1, name))}</div>
      )}
      {value.repeat === "MONTHLY" && (
        <>
          <div className="grid max-w-md grid-cols-7 gap-1">
            {Array.from({ length: 31 }, (_, i) => choice(i + 1, i + 1))}
          </div>
          <p className="text-xs text-muted">Months without a chosen day, such as the 31st, are skipped.</p>
        </>
      )}
      {value.repeat === "YEARLY" && (
        <div className="flex flex-wrap items-center gap-2">
          {days.map((day) => (
            <button key={day} type="button" className="btn" aria-label={`Remove ${pad(Math.floor(day / 100))}-${pad(day % 100)}`} onClick={() => toggle(day)}>
              {new Date(Date.UTC(2028, Math.floor(day / 100) - 1, day % 100)).toLocaleDateString("en-GB", {
                day: "numeric",
                month: "long",
                timeZone: "UTC",
              })}{" "}
              ×
            </button>
          ))}
          <label className="flex items-center gap-2 text-sm text-muted">
            Add a date
            <input
              type="date"
              className="field"
              value=""
              onChange={(e) => {
                const [, month, day] = e.target.value.split("-").map(Number);
                if (day && !days.includes(month * 100 + day)) toggle(month * 100 + day);
              }}
            />
          </label>
        </div>
      )}
    </div>
  );
}
