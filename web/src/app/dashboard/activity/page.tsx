"use client";
import { Activity } from "lucide-react";
import { ActivitySummary, ModuleShell } from "@/components/module-page";

export default function ActivityPage() {
  return (
    <ModuleShell
      icon={Activity}
      eyebrow="Module · Activity"
      title="Activity"
      description="Developer activity for your public page — visits, visitors and where they came from. Coding-platform sync (GitHub, LeetCode) joins this tab when it ships; until then only real Shilp analytics are shown."
      status="Live — powered by your Showcase analytics"
    >
      <ActivitySummary />
    </ModuleShell>
  );
}
