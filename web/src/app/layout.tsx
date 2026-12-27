import type { Metadata } from "next";
import { Inter, Lexend, Open_Sans, Roboto_Mono } from "next/font/google";
import type { ReactNode } from "react";
import { AuthProvider } from "@/lib/auth";
import { themeInitScript } from "@/components/theme";
import "./globals.css";

// Phase 9 Premium Enterprise SaaS typography: Lexend headings,
// Inter interface, Open Sans body, Roboto Mono technical data.
const heading = Lexend({ subsets: ["latin"], variable: "--font-heading", display: "swap" });
const sans = Inter({ subsets: ["latin"], variable: "--font-sans", display: "swap" });
const body = Open_Sans({ subsets: ["latin"], variable: "--font-body", display: "swap" });
const mono = Roboto_Mono({ subsets: ["latin"], variable: "--font-mono", display: "swap" });

export const metadata: Metadata = {
  metadataBase: new URL(
    (process.env.NEXT_PUBLIC_SITE_URL ?? "http://localhost:3000").replace(/\/$/, ""),
  ),
  title: { default: "Shilp — Craft your proof of work", template: "%s · Shilp" },
  description:
    "Shilp turns your projects, experience, and achievements into a public page under your own name — starting with Showcase, your portfolio module.",
};

export default function RootLayout({ children }: { children: ReactNode }) {
  return (
    <html lang="en" suppressHydrationWarning className={`${heading.variable} ${sans.variable} ${body.variable} ${mono.variable}`}>
      <head>
        <script dangerouslySetInnerHTML={{ __html: themeInitScript }} />
      </head>
      <body>
        <a href="#main-content" className="skip-link">
          Skip to main content
        </a>
        <AuthProvider>{children}</AuthProvider>
      </body>
    </html>
  );
}
