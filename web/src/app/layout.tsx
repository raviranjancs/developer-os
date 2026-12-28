import type { Metadata, Viewport } from "next";
import { brand } from "@/lib/brand";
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

const SITE_DESCRIPTION =
  "Sign up, fill in your admin panel, and publish your public portfolio page at /u/your-username.";

export const metadata: Metadata = {
  metadataBase: new URL(
    (process.env.NEXT_PUBLIC_SITE_URL ?? "http://localhost:3000").replace(/\/$/, ""),
  ),
  title: { default: `${brand.name} — Your developer portfolio`, template: `%s · ${brand.name}` },
  description: SITE_DESCRIPTION,
  applicationName: `${brand.name}`,
  keywords: ["developer portfolio", "portfolio builder", "resume", `${brand.name}`],
  robots: { index: true, follow: true },
  openGraph: {
    type: "website",
    siteName: `${brand.name}`,
    title: `${brand.name} — Your developer portfolio`,
    description: SITE_DESCRIPTION,
    url: "/",
    locale: "en_US",
  },
  twitter: {
    card: "summary",
    title: `${brand.name} — Your developer portfolio`,
    description: SITE_DESCRIPTION,
  },
  formatDetection: { telephone: false },
};

export const viewport: Viewport = {
  width: "device-width",
  initialScale: 1,
  themeColor: [
    { media: "(prefers-color-scheme: light)", color: "#F7FAF9" },
    { media: "(prefers-color-scheme: dark)", color: "#0B0F14" },
  ],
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
