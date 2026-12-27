import type { PublicPortfolio } from "@/lib/api";
import { ShowcasePage } from "@/components/showcase/public-page";

/**
 * Showcase Default — the Phase 4 editorial original, wrapped unchanged
 * as a Phase 5 template. Accent/mode are applied by the dispatcher
 * wrapper around this component.
 */
export function ShowcaseDefaultTemplate({
  data,
  preview = false,
}: {
  data: PublicPortfolio;
  preview?: boolean;
}) {
  return (
    <div data-template="showcase-default">
      <ShowcasePage data={data} preview={preview} />
    </div>
  );
}
