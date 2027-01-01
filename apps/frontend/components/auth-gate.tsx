"use client";

import { FormEvent, useEffect, useState } from "react";
import { Nav } from "./nav";

/** Shows the app only to a signed-in user. The backend enforces this; the screen is for convenience. */
export function AuthGate({ children }: { children: React.ReactNode }) {
  const [state, setState] = useState<"checking" | "signedOut" | "signedIn">("checking");
  const [password, setPassword] = useState("");
  const [error, setError] = useState<string>();

  useEffect(() => {
    fetch("/api/v1/auth/me").then((response) => {
      if (response.ok) return setState("signedIn");
      setState("signedOut");
      if (response.status !== 401) setError(`Could not reach the backend (HTTP ${response.status}). Restart it.`);
    });
  }, []);

  async function signIn(event: FormEvent) {
    event.preventDefault();
    setError(undefined);
    const response = await fetch("/api/v1/auth/login", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ password }),
    });
    if (response.ok) {
      setPassword("");
      setState("signedIn");
    } else {
      setError(response.status === 401 ? "Wrong password." : `Sign-in failed (HTTP ${response.status}).`);
    }
  }

  if (state === "checking") return null;
  if (state === "signedOut") {
    return (
      <main className="flex h-full w-full items-center justify-center p-4">
        <form onSubmit={signIn} className="card w-full max-w-sm space-y-3">
          <h1 className="text-2xl font-semibold text-accent">Avisera</h1>
          <input
            type="password"
            aria-label="Password"
            placeholder="Password"
            autoComplete="current-password"
            required
            className="field w-full"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
          />
          {error && <p role="alert" className="alert">{error}</p>}
          <button className="btn btn-primary w-full">Sign in</button>
        </form>
      </main>
    );
  }
  return (
    <>
      <Nav />
      <div className="min-h-0 min-w-0 flex-1 overflow-y-auto">{children}</div>
    </>
  );
}
