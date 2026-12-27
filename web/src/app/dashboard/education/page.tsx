"use client";

import { PageHeading } from "@/components/ui";
import { CrudSection } from "@/components/crud";

export default function EducationPage() {
  return (
    <div className="space-y-10">
      <PageHeading
        eyebrow="Admin Panel"
        title="Education"
        description="Institutions and qualifications, most recent first."
      />
      <CrudSection
        segment="education"
        title="Education history"
        description="Degrees, diplomas, and substantial programs of study."
        addLabel="Add education"
        emptyText="No education entries yet. Add your highest or most recent qualification."
        titleKeys={["institution", "degree"]}
        subtitleKeys={["degree", "field"]}
        fields={[
          { key: "institution", label: "Institution", required: true, placeholder: "Indian Institute of Technology" },
          { key: "degree", label: "Degree", required: true, half: true, placeholder: "B.Tech" },
          { key: "field", label: "Field of study", required: true, half: true, placeholder: "Computer Science" },
          { key: "startDate", label: "Start date", type: "date", required: true, half: true },
          { key: "endDate", label: "End date", type: "date", half: true, hint: "Leave blank if still studying." },
          { key: "grade", label: "Grade", half: true, placeholder: "8.9 CGPA" },
          { key: "description", label: "Description", type: "textarea", placeholder: "Focus areas, thesis, honors, relevant coursework." },
          { key: "displayOrder", label: "Display order", type: "number", half: true, placeholder: "1", hint: "Lower numbers appear first." },
        ]}
      />
    </div>
  );
}
