"use client";

import { PageHeading } from "@/components/ui";
import { CrudSection } from "@/components/crud";

export default function AchievementsPage() {
  return (
    <div className="space-y-14">
      <PageHeading
        eyebrow="Admin Panel"
        title="Achievements & certifications"
        description="Awards, honors, and credentials — the receipts behind the story."
      />
      <CrudSection
        segment="achievements"
        title="Achievements"
        description="Awards, competition results, publications, and honors."
        addLabel="Add achievement"
        emptyText="No achievements yet. Add an award, honor, or milestone worth showing."
        titleKeys={["title"]}
        subtitleKeys={["organization", "date"]}
        fields={[
          { key: "title", label: "Title", required: true, placeholder: "Best Final-Year Project" },
          { key: "organization", label: "Organization", required: true, half: true, placeholder: "Issuing organization" },
          { key: "date", label: "Date", type: "date", required: true, half: true },
          { key: "description", label: "Description", type: "textarea", placeholder: "What it recognized and why it mattered." },
          { key: "proofUrl", label: "Proof URL", type: "url", half: true, placeholder: "https://…" },
          { key: "displayOrder", label: "Display order", type: "number", half: true, placeholder: "1", hint: "Lower numbers appear first." },
        ]}
      />
      <CrudSection
        segment="certifications"
        title="Certifications"
        description="Professional certificates with verifiable credentials."
        addLabel="Add certification"
        emptyText="No certifications yet. Add a certificate and link its credential page."
        titleKeys={["title", "name"]}
        subtitleKeys={["issuer", "date", "issueDate"]}
        fields={[
          { key: "title", label: "Title", required: true, placeholder: "AWS Certified Solutions Architect" },
          { key: "issuer", label: "Issuer", required: true, half: true, placeholder: "Amazon Web Services" },
          { key: "issueDate", label: "Issue date", type: "date", required: true, half: true },
          { key: "description", label: "Description", type: "textarea", placeholder: "Scope of the certification and what it covered." },
          { key: "credentialUrl", label: "Credential URL", type: "url", half: true, placeholder: "https://…" },
          { key: "displayOrder", label: "Display order", type: "number", half: true, placeholder: "1", hint: "Lower numbers appear first." },
        ]}
      />
    </div>
  );
}
