import Link from "next/link";

export const PAGES = [
  { href: "/finance", label: "Finance" },
  { href: "/notes", label: "Notes" },
  { href: "/calendar", label: "Calendar" },
];

export function PageHeader({ title }: { title: string }) {
  return (
    <header className="flex flex-wrap items-center gap-4">
      <h1 className="flex-1 text-xl font-semibold">{title}</h1>
      <Link href="/" className="underline">
        Chat
      </Link>
      {PAGES.filter((p) => p.label !== title).map((p) => (
        <Link key={p.href} href={p.href} className="underline">
          {p.label}
        </Link>
      ))}
    </header>
  );
}
