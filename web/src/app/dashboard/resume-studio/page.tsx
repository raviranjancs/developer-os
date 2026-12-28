import { redirect } from "next/navigation";

/**
 * Phase 17: the auto-generated resume lives in the Resume tab
 * (/dashboard/resume), like the legacy resume builder. This old
 * Phase 12-removed route redirects there instead of the dashboard.
 */
export default function Page() {
  redirect("/dashboard/resume");
}
