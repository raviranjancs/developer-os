/**
 * Module registry + feature flags (VEYRA Phase 1).
 * Single source of truth for which platform modules exist and whether
 * they are live. UI must not present a non-live module as operational:
 * `status: "soon"` renders a Coming-soon state, `dormant` is hidden.
 * Flags can be overridden at build time: NEXT_PUBLIC_FEATURE_<ID>=on|off
 * (id upper-cased, dashes -> underscores). No fake UI is created here.
 */
export type ModuleStatus = "live" | "soon" | "dormant";

export interface PlatformModule {
  id: string;
  label: string;
  domain: string;
  status: ModuleStatus;
  href?: string;
}

export const platformModules: PlatformModule[] = [
  { id: "identity", label: "Identity & Profile", domain: "identity", status: "live", href: "/dashboard" },
  { id: "portfolio", label: "Portfolio", domain: "portfolio", status: "live", href: "/dashboard/showcase" },
  { id: "social", label: "Social", domain: "social", status: "live", href: "/social" },
  { id: "feed", label: "Home Feed", domain: "social", status: "live", href: "/home" },
  { id: "discovery", label: "Discovery & Search", domain: "discovery", status: "live", href: "/search" },
  { id: "resume", label: "Resume Studio", domain: "resume", status: "live", href: "/dashboard/resume" },
  { id: "writing", label: "Writing Studio", domain: "writing", status: "live", href: "/dashboard/writing" },
  { id: "developer", label: "Developer Studio", domain: "developer", status: "live", href: "/dashboard/snippets" },
  { id: "business", label: "Business Portfolio", domain: "business", status: "live", href: "/dashboard/business" },
  { id: "organizations", label: "Organizations & Teams", domain: "organization", status: "live", href: "/dashboard/organizations" },
  { id: "ai", label: "AI Assistant (BYOK)", domain: "ai", status: "live", href: "/dashboard/ai-config" },
  { id: "ai-studio", label: "AI Studio", domain: "ai", status: "live", href: "/dashboard/ai-studio" },
  { id: "latex", label: "LaTeX Editor", domain: "creator", status: "live", href: "/dashboard/latex" },
  { id: "playground", label: "Code Playground", domain: "developer", status: "live", href: "/dashboard/playground" },
  { id: "billing", label: "Premium & Billing", domain: "billing", status: "live", href: "/dashboard/billing" },
  { id: "templates", label: "Templates", domain: "templates", status: "dormant" },
  { id: "workspace", label: "Workspace", domain: "business", status: "dormant" },
];

export function isModuleEnabled(id: string): boolean {
  const mod = platformModules.find((m) => m.id === id);
  if (!mod) return false;
  const override =
    process.env[`NEXT_PUBLIC_FEATURE_${id.toUpperCase().replace(/-/g, "_")}`];
  if (override === "on") return true;
  if (override === "off") return false;
  return mod.status === "live";
}
