"use client";

import { PageHeading } from "@/components/ui";
import { CrudSection } from "@/components/crud";

export default function SkillsPage() {
  return (
    <div className="space-y-10">
      <PageHeading
        eyebrow="Admin Panel"
        title="Skills Matrix"
        description="Tools and crafts, grouped by category. Rate proficiency honestly — your projects are the evidence."
      />
      <CrudSection
        segment="skills"
        title="Skills Matrix"
        description="Languages, frameworks, platforms, and practices."
        addLabel="Add skill"
        emptyText="No skills yet. Add the tools you reach for most."
        titleKeys={["name"]}
        subtitleKeys={["category", "proficiency"]}
        fields={[
          { key: "name", label: "Skill", required: true, half: true, placeholder: "TypeScript" },
          { key: "category", label: "Category", required: true, half: true, placeholder: "Languages" },
          { key: "proficiency", label: "Proficiency (0–100)", type: "number", half: true, placeholder: "80", hint: "0 = learning, 100 = expert." },
          { key: "displayOrder", label: "Display order", type: "number", half: true, placeholder: "1", hint: "Lower numbers appear first." },
        ]}
      />
    </div>
  );
}
