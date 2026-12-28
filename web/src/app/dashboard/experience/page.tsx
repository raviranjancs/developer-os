"use client";

import { PageHeading } from "@/components/ui";
import { CrudSection } from "@/components/crud";

export default function ExperiencePage() {
  return (
    <div className="space-y-10">
      <PageHeading
        eyebrow="Admin Panel"
        title="Internships & Career"
        description="Internships, industrial training and roles you have held. Internship entries appear in the Internships & Industrial Training panel on your public page, with offer-letter and completion-certificate links."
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
          { key: "employmentType", label: "Employment type", type: "select", half: true, options: ["Full-time", "Part-time", "Contract", "Freelance", "Internship", "Industrial Training", "Self-employed"] },
          { key: "location", label: "Location", half: true, placeholder: "Bengaluru, India" },
          { key: "startDate", label: "Start date", type: "date", required: true, half: true },
          { key: "endDate", label: "End date", type: "date", half: true, hint: "Leave blank if this is your current role." },
          { key: "current", label: "Current role", type: "checkbox", half: true, hint: "Shows as Present on your public page and resume." },
          { key: "technologies", label: "Technologies", half: true, placeholder: "Java, Spring Boot, PostgreSQL" },
          { key: "description", label: "Description", type: "textarea", placeholder: "What you owned, built, and improved — with outcomes where you can." },
          { key: "responsibilities", label: "Responsibilities", type: "textarea", placeholder: "Key responsibilities in this role." },
          { key: "achievements", label: "Achievements", type: "textarea", placeholder: "Outcomes and recognition in this role." },
          { key: "offerLetterUrl", label: "Offer letter URL", type: "url", half: true, placeholder: "https://…/offer-letter.pdf", hint: "Internships: shown as a verified link on your public page." },
          { key: "certificateUrl", label: "Completion certificate URL", type: "url", half: true, placeholder: "https://…/certificate.pdf", hint: "Internships: shown as a verified link on your public page." },
          { key: "displayOrder", label: "Display order", type: "number", half: true, placeholder: "1", hint: "Lower numbers appear first." },
        ]}
      />
    </div>
  );
}
