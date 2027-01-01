"use client";

import { FormEvent, useState } from "react";
import { EnhanceButton } from "@/components/enhance-button";
import { EventInput, sendJson } from "@/lib/api";
import { RepeatFields } from "./repeat-fields";

/** Adds or edits an event, and confirms one proposed from "/schedule". */
export function EventForm(props: { initial: EventInput; id?: number; onSaved: () => void; onCancel?: () => void }) {
  const [value, setValue] = useState(props.initial);
  const [error, setError] = useState<string>();
  const [saving, setSaving] = useState(false);

  async function save(event: FormEvent) {
    event.preventDefault();
    setSaving(true);
    setError(undefined);
    try {
      if (props.id === undefined) await sendJson("POST", "/events", value);
      else await sendJson("PUT", `/events/${props.id}`, value);
      setValue({ ...value, title: "", time: null, description: "", repeat: "NONE", repeatDays: [], repeatUntil: null });
      props.onSaved();
    } catch (e) {
      setError(e instanceof Error ? e.message : String(e));
    } finally {
      setSaving(false);
    }
  }

  return (
    <form onSubmit={save} className="flex flex-wrap gap-2">
      <input
        aria-label="Title"
        className="field min-w-40 flex-1"
        required
        maxLength={200}
        placeholder="Title"
        value={value.title}
        onChange={(e) => setValue({ ...value, title: e.target.value })}
      />
      <input
        aria-label="Date"
        className="field"
        type="date"
        required
        value={value.date}
        onChange={(e) => setValue({ ...value, date: e.target.value })}
      />
      <input
        aria-label="Time (empty means all day)"
        className="field"
        type="time"
        value={value.time ?? ""}
        onChange={(e) => setValue({ ...value, time: e.target.value || null })}
      />
      <RepeatFields value={value} onChange={(change) => setValue((v) => ({ ...v, ...change }))} />
      <textarea
        aria-label="Description"
        className="field h-24 w-full"
        maxLength={5000}
        placeholder="Description (optional)"
        value={value.description}
        onChange={(e) => setValue({ ...value, description: e.target.value })}
      />
      <EnhanceButton text={value.description} onAccept={(description) => setValue((v) => ({ ...v, description }))} />
      <button className="btn btn-primary" disabled={saving}>
        {props.id === undefined ? "Save" : "Update"}
      </button>
      {props.onCancel && (
        <button type="button" className="btn" onClick={props.onCancel}>
          Cancel
        </button>
      )}
      {error && <p role="alert" className="alert w-full">{error}</p>}
    </form>
  );
}
