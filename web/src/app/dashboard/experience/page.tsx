"use client";

import { PageHeading } from "@/components/ui";
import { CrudSection } from "@/components/crud";

export default function ExperiencePage() {
  return (
    <div className="space-y-10">
      <PageHeading
        eyebrow="Admin Panel"
        title="Internships & Career"
        description="Roles you have held, in the order you want them read. Leave the end date blank for your current role."
      />
      <CrudSection
        segment="experiences"
        title="Work experience"
        description="Employers, clients, and independent work all count."
        addLabel="Add experience"
        emptyText="No experience entries yet. Add your current or most recent role first."
        titleKeys={["role", "title", "organization", "company"]}
        subtitleKeys={["organization", "company", "employmentType"]}
        fields={[
          { key: "role", label: "Role / title", required: true, half: true, placeholder: "Senior Software Engineer" },
          { key: "company", label: "Organization / company", required: true, half: true, placeholder: "Acme Labs" },
          { key: "employmentType", label: "Employment type", type: "select", half: true, options: ["Full-time", "Part-time", "Contract", "Freelance", "Internship", "Self-employed"] },
          { key: "location", label: "Location", half: true, placeholder: "Bengaluru, India" },
          { key: "startDate", label: "Start date", type: "date", required: true, half: true },
          { key: "endDate", label: "End date", type: "date", half: true, hint: "Leave blank if this is your current role." },
          { key: "current", label: "Current role", type: "checkbox", half: true, hint: "Shows as Present on your public page and resume." },
          { key: "technologies", label: "Technologies", half: true, placeholder: "Java, Spring Boot, PostgreSQL" },
          { key: "description", label: "Description", type: "textarea", placeholder: "What you owned, built, and improved — with outcomes where you can." },
          { key: "displayOrder", label: "Display order", type: "number", half: true, placeholder: "1", hint: "Lower numbers appear first." },
        ]}
      />
    </div>
  );
}
