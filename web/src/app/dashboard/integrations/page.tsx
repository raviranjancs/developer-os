import { redirect } from "next/navigation";

/**
 * Phase 10: this module lives inside the single Workspace tab.
 * Keep the old route working by redirecting to its Workspace section.
 */
export default function Page() {
  redirect("/dashboard/workspace?section=integrations");
}
