"use client";

import { FormEvent, useCallback, useEffect, useState } from "react";
import { Page } from "@/components/nav";
import { Design, Version, getJson, postJson, remove } from "@/lib/api";
import { ExportForm } from "./export-form";
import { ImageInput } from "./image-input";

const STATUS = {
  WRITING: "Gemini is writing the script…",
  READY: "Script ready. Review it and press Run.",
  RUNNING: "Blender is building the model…",
  RENDERED: "Rendered",
  FAILED: "Failed",
};

const preview = (id: number) => `/api/v1/designs/versions/${id}/preview`;

export function DesignStudio() {
  const [designs, setDesigns] = useState<Design[]>([]);
  const [designId, setDesignId] = useState<number>(); // undefined shows the new-model form
  const [versionId, setVersionId] = useState<number>();
  const [name, setName] = useState("");
  const [text, setText] = useState("");
  const [image, setImage] = useState<string>();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string>();

  const load = useCallback(() => getJson<Design[]>("/designs").then(setDesigns).catch((e: Error) => setError(e.message)), []);

  useEffect(() => {
    load();
  }, [load]);

  const working = designs.some((d) => d.versions.some((v) => v.status === "WRITING" || v.status === "RUNNING"));
  useEffect(() => {
    if (!working) return;
    const timer = setInterval(load, 3000);
    return () => clearInterval(timer);
  }, [working, load]);

  const design = designs.find((d) => d.id === designId);
  // The newest version until the user picks another.
  const version: Version | undefined = design?.versions.find((v) => v.id === versionId) ?? design?.versions.at(-1);

  function open(id?: number) {
    setDesignId(id);
    setVersionId(undefined);
    setText("");
    setImage(undefined);
    setError(undefined);
  }

  async function act(action: () => Promise<void>) {
    setBusy(true);
    setError(undefined);
    try {
      await action();
      await load();
    } catch (e) {
      setError(e instanceof Error ? e.message : String(e));
    } finally {
      setBusy(false);
    }
  }

  function create(event: FormEvent) {
    event.preventDefault();
    act(async () => {
      const { id } = await postJson<{ id: number }>("/designs", { name, request: text, image });
      setName("");
      open(id);
    });
  }

  function revise(event: FormEvent) {
    event.preventDefault();
    if (!design || !version) return;
    act(async () => {
      await postJson(`/designs/${design.id}/versions`, { baseVersionId: version.id, request: text, image });
      setText("");
      setImage(undefined);
      setVersionId(undefined);
    });
  }

  function destroy() {
    if (!design || !window.confirm(`Delete "${design.name}" and all its versions? Exported files stay.`)) return;
    act(async () => {
      await remove(`/designs/${design.id}`);
      open();
    });
  }

  return (
    <Page title="Design" subtitle="Describe a model, compare versions, and export the one you like to Unity.">
      <div className="flex flex-wrap items-center gap-2">
        <select
          aria-label="Model"
          className="field"
          value={designId ?? ""}
          onChange={(e) => open(e.target.value ? Number(e.target.value) : undefined)}
        >
          <option value="">New model…</option>
          {designs.map((d) => (
            <option key={d.id} value={d.id}>
              {d.name}
            </option>
          ))}
        </select>
        {design && (
          <button className="link link-danger" disabled={busy} onClick={destroy}>
            Delete model
          </button>
        )}
      </div>
      {error && <p role="alert" className="alert">{error}</p>}
      <p className="text-xs text-muted">
        Your description, the script, its render and any reference picture are sent to Google.
      </p>

      {!design && (
        <form onSubmit={create} className="card space-y-3">
          <h2 className="card-title">New model</h2>
          <input
            aria-label="Name"
            className="field w-full"
            required
            maxLength={60}
            placeholder="Name, such as Artillery"
            value={name}
            onChange={(e) => setName(e.target.value)}
          />
          <textarea
            aria-label="Description"
            className="field h-32 w-full"
            required
            maxLength={2000}
            placeholder="Describe it, such as: a self-propelled artillery with a long raised barrel"
            value={text}
            onChange={(e) => setText(e.target.value)}
          />
          <ImageInput value={image} onChange={setImage} onError={setError} />
          <button className="btn btn-primary" disabled={busy}>
            Write script
          </button>
        </form>
      )}

      {design && version && (
        <>
          <div className="flex gap-3 overflow-x-auto pb-2">
            {design.versions.map((v, i) => (
              <button
                key={v.id}
                aria-pressed={v.id === version.id}
                onClick={() => setVersionId(v.id)}
                className={`w-36 shrink-0 rounded-lg border p-2 text-left text-xs ${v.id === version.id ? "border-accent bg-soft" : "border-line bg-surface"}`}
              >
                {v.status === "RENDERED" ? (
                  // Behind the login cookie, which the image optimiser would not send.
                  // eslint-disable-next-line @next/next/no-img-element
                  <img src={preview(v.id)} alt={`Version ${i + 1}`} className="aspect-square w-full object-contain" />
                ) : (
                  <span className="flex aspect-square items-center justify-center text-muted">{v.status.toLowerCase()}</span>
                )}
                <span className="font-semibold">Version {i + 1}</span>
                <span className="block truncate text-muted">{v.request}</span>
              </button>
            ))}
          </div>

          <section className="card space-y-3">
            <p className="text-sm font-semibold" role="status">{STATUS[version.status]}</p>
            <p className="text-sm text-muted">{version.request}</p>
            {version.status === "RENDERED" && (
              <>
                {/* eslint-disable-next-line @next/next/no-img-element */}
                <img src={preview(version.id)} alt="Selected version" className="mx-auto w-full max-w-xl" />
                <ExportForm key={version.id} versionId={version.id} designName={design.name} />
              </>
            )}
            {version.error && <pre className="alert max-h-48 overflow-auto text-xs whitespace-pre-wrap">{version.error}</pre>}
            {version.script && (
              <details key={version.id} open={version.status === "READY"}>
                <summary className="text-sm">Script</summary>
                <pre className="mt-2 max-h-96 overflow-auto rounded-md border border-line bg-soft p-3 text-xs">{version.script}</pre>
              </details>
            )}
            {version.status === "READY" && (
              <>
                <p className="text-sm text-muted">It runs in a sandbox with no network and no access to your other files.</p>
                <button
                  className="btn btn-primary"
                  disabled={busy}
                  onClick={() => act(() => postJson(`/designs/versions/${version.id}/run`))}
                >
                  Run in Blender
                </button>
              </>
            )}
          </section>

          {version.script && (
            <form onSubmit={revise} className="card space-y-3">
              <h2 className="card-title">Change the selected version</h2>
              <textarea
                aria-label="Change"
                className="field h-24 w-full"
                required
                maxLength={2000}
                placeholder={version.status === "FAILED" ? "Fix the error" : "Such as: longer barrel, raised higher"}
                value={text}
                onChange={(e) => setText(e.target.value)}
              />
              <ImageInput value={image} onChange={setImage} onError={setError} />
              <button className="btn btn-primary" disabled={busy}>
                Write new version
              </button>
            </form>
          )}
        </>
      )}
    </Page>
  );
}
