import type { Metadata } from "next";
import { Nav } from "@/components/nav";
import "./globals.css";

export const metadata: Metadata = {
  title: "Avisera",
  description: "Personal AI assistant",
};

export default function RootLayout({ children }: LayoutProps<"/">) {
  return (
    <html lang="en" className="h-full antialiased">
      <body className="flex h-full flex-col md:flex-row">
        <Nav />
        <div className="min-h-0 min-w-0 flex-1 overflow-y-auto">{children}</div>
      </body>
    </html>
  );
}
