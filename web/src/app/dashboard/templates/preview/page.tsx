import { redirect } from "next/navigation";

/**
 * Phase 12 simplification: this extra feature was removed from the
 * product surface (clone admin panel + public panel, multiuser only).
 * Backend code/data stay dormant for safety; the route redirects to
 * the dashboard.
 */
export default function Page() {
  redirect("/dashboard");
}
