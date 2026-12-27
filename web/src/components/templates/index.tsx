import type { PublicPortfolio } from "@/lib/api";
import { normalizeAccent, normalizeMode } from "@/lib/templates";
import { ShowcaseDefaultTemplate } from "./showcase-default";
import { MinimalDeveloperTemplate } from "./minimal-developer";
import { EditorialTemplate } from "./editorial";
import { TechnicalEngineerTemplate } from "./technical-engineer";
import { ModernProfessionalTemplate } from "./modern-professional";
import { OneaiosDeveloperTemplate } from "./oneaios-developer";

/**
 * Template dispatcher (Phase 5).
 *
 * Switches on the snapshot's templateKey; unknown keys fall back to
 * Showcase Default so a page published with a retired template still
 * renders. Templates are trusted React components only — user/seller
 * JavaScript is never executed and user content is never injected as
 * HTML.
 *
 * themeOptions are applied on the wrapper: data-accent scopes the accent
 * design tokens (see globals.css; unknown accent -> ink, absent accent
 * keeps the site default) and mode=light|dark forces that scheme inside
 * the sheet while mode=auto follows the visitor.
 */
export function TemplateRenderer({
  data,
  preview = false,
}: {
  data: PublicPortfolio;
  preview?: boolean;
}) {
  const accent = normalizeAccent(data.themeOptions?.accent);
  const mode = normalizeMode(data.themeOptions?.mode);

  const template = (() => {
    switch (data.templateKey) {
      case "minimal-developer":
        return <MinimalDeveloperTemplate data={data} preview={preview} />;
      case "editorial":
        return <EditorialTemplate data={data} preview={preview} />;
      case "technical-engineer":
        return <TechnicalEngineerTemplate data={data} preview={preview} />;
      case "oneaios-developer":
        return <OneaiosDeveloperTemplate data={data} preview={preview} />;
      case "modern-professional":
        return <ModernProfessionalTemplate data={data} preview={preview} />;
      case "showcase-default":
      default:
        return <ShowcaseDefaultTemplate data={data} preview={preview} />;
    }
  })();

  return (
    <div
      data-accent={accent}
      className={`rounded-xl border border-line bg-bg px-5 py-8 text-ink sm:px-8 sm:py-10 ${
        mode === "auto" ? "" : mode
      }`}
    >
      {template}
    </div>
  );
}
