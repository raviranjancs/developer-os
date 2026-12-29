import { PageHeading } from "@/components/ui";
import { LatexStudio } from "@/components/latex-studio";

/**
 * VEYRA Phase 8 LaTeX editor (per-user, owner-scoped
 * /me/latex-documents). PDF compilation stays honestly Coming Soon
 * until the isolated compile service is configured — see
 * docs/VEYRA_LATEX.md.
 */
export default function Page() {
  return (
    <div className="space-y-8">
      <PageHeading
        eyebrow="Create"
        title="LaTeX Editor"
        description="Write LaTeX documents from templates, autosaved as you type, and compile them to PDF."
      />
      <LatexStudio />
    </div>
  );
}
