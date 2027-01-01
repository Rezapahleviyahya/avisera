"use client";

import { FormEvent, useEffect, useState } from "react";
import { getJson, postJson } from "@/lib/api";

const fileName = (name: string) => name.trim().replace(/[^A-Za-z0-9_-]+/g, "_").slice(0, 60) || "model";

/** Copies the chosen version into a Unity project. */
export function ExportForm({ versionId, designName }: { versionId: number; designName: string }) {
  const [projects, setProjects] = useState<string[]>([]);
  const [project, setProject] = useState("");
  const [name, setName] = useState(fileName(designName));
  const [message, setMessage] = useState<string>();

  useEffect(() => {
    getJson<string[]>("/designs/unity-projects")
      .then((all) => {
        setProjects(all);
        setProject(all[0] ?? "");
      })
      .catch((e: Error) => setMessage(e.message));
  }, []);

  async function save(overwrite: boolean) {
    try {
      const result = await postJson<{ path: string }>(`/designs/versions/${versionId}/export`, { project, name, overwrite });
      setMessage(`Exported to ${project}/${result.path}`);
    } catch (e) {
      const error = e as Error & { status?: number };
      if (error.status === 409 && !overwrite && window.confirm(`${name}.fbx already exists in ${project}. Replace it?`)) {
        return save(true);
      }
      setMessage(error.message);
    }
  }

  function submit(event: FormEvent) {
    event.preventDefault();
    setMessage(undefined);
    save(false);
  }

  if (projects.length === 0) return <p className="text-sm text-muted">{message ?? "No Unity project found."}</p>;
  return (
    <form onSubmit={submit} className="flex flex-wrap items-center gap-2">
      <select aria-label="Unity project" className="field" value={project} onChange={(e) => setProject(e.target.value)}>
        {projects.map((p) => (
          <option key={p}>{p}</option>
        ))}
      </select>
      <input
        aria-label="File name"
        className="field"
        required
        pattern="[A-Za-z0-9_\-]{1,60}"
        title="Letters, digits, - and _"
        value={name}
        onChange={(e) => setName(e.target.value)}
      />
      <button className="btn btn-primary">Export to Unity</button>
      {message && <p role="status" className="w-full text-sm">{message}</p>}
    </form>
  );
}
