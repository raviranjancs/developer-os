import { PageHeading } from "@/components/ui";
import { PlaygroundStudio } from "@/components/playground-studio";
export default function Page() {
  return (
    <div className="space-y-8">
      <PageHeading eyebrow="Developer" title="Code Playground"
        description="Write, save and share code in 8 languages. Private by default; make it public to share an unguessable link. Running executes in an isolated sandbox once it is configured — until then Run honestly shows Coming soon." />
      <PlaygroundStudio />
    </div>
  );
}
