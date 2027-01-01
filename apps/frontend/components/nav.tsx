"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";

const PAGES = [
  { href: "/", label: "Chat" },
  { href: "/finance", label: "Finance" },
  { href: "/notes", label: "Notes" },
  { href: "/calendar", label: "Calendar" },
  { href: "/design", label: "Design" },
];

/** The one place to move between pages: a sidebar on wide screens, a top bar on narrow ones. */
export function Nav() {
  const path = usePathname();
  return (
    <nav className="flex shrink-0 items-center gap-1 overflow-x-auto border-b border-line bg-surface px-3 py-2 md:w-48 md:flex-col md:items-stretch md:border-r md:border-b-0 md:py-5">
      <span className="mr-3 font-serif text-xl font-semibold tracking-wide text-accent md:mr-0 md:mb-5 md:px-3">Avisera</span>
      {PAGES.map((p) => (
        <Link
          key={p.href}
          href={p.href}
          aria-current={path === p.href ? "page" : undefined}
          className="rounded-md px-3 py-2 text-sm text-muted hover:bg-soft aria-[current=page]:bg-soft aria-[current=page]:font-semibold aria-[current=page]:text-accent"
        >
          {p.label}
        </Link>
      ))}
      <button
        className="rounded-md px-3 py-2 text-left text-sm whitespace-nowrap text-muted hover:bg-soft md:mt-auto"
        onClick={() => fetch("/api/v1/auth/logout", { method: "POST" }).then(() => window.location.reload())}
      >
        Sign out
      </button>
    </nav>
  );
}

export function Page({ title, subtitle, children }: { title: string; subtitle: string; children: React.ReactNode }) {
  return (
    <main className="mx-auto w-full max-w-5xl space-y-5 p-4 md:p-8">
      <header className="border-b border-line pb-4">
        <h1 className="text-3xl font-semibold">{title}</h1>
        <p className="mt-1 text-sm text-muted">{subtitle}</p>
      </header>
      {children}
    </main>
  );
}
