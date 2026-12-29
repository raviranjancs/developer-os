import { PageHeading } from "@/components/ui";
import { SnippetsStudio } from "@/components/snippets-studio";
export default function Page() {
  return (
    <div className="space-y-8">
      <PageHeading eyebrow="Developer" title="Code Snippets"
        description="Reusable code, private by default. Make a snippet public to share it with an unguessable link." />
      <SnippetsStudio />
    </div>
  );
}
