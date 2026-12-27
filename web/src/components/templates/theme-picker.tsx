"use client";

import { Check, Monitor, Moon, Sun } from "lucide-react";
import { ACCENTS, MODES, type AccentKey, type ModeKey } from "@/lib/templates";

const MODE_ICONS = { auto: Monitor, light: Sun, dark: Moon } as const;

/** Accent swatches + mode segmented control for template themeOptions. */
export function ThemePicker({
  accent,
  mode,
  onAccent,
  onMode,
  compact = false,
}: {
  accent: AccentKey;
  mode: ModeKey;
  onAccent: (accent: AccentKey) => void;
  onMode: (mode: ModeKey) => void;
  compact?: boolean;
}) {
  return (
    <div className={`flex flex-wrap items-center gap-x-8 gap-y-4 ${compact ? "" : ""}`}>
      <div>
        {!compact && (
          <p className="label" id="accent-label">
            Accent
          </p>
        )}
        <div className="flex flex-wrap items-center gap-2" role="group" aria-labelledby={compact ? undefined : "accent-label"} aria-label={compact ? "Accent" : undefined}>
          {ACCENTS.map((a) => {
            const active = a.key === accent;
            return (
              <button
                key={a.key}
                type="button"
                aria-pressed={active}
                title={a.label}
                onClick={() => onAccent(a.key)}
                className={`inline-flex items-center gap-2 rounded-full border py-1.5 pl-1.5 pr-3 text-xs font-medium transition ${
                  active
                    ? "border-accent bg-accent-soft text-accent"
                    : "border-line bg-surface text-muted hover:border-faint hover:text-ink"
                }`}
              >
                <span
                  aria-hidden
                  className="flex h-5 w-5 items-center justify-center rounded-full border border-black/10 text-white"
                  style={{ backgroundColor: a.swatch }}
                >
                  {active && <Check size={12} aria-hidden />}
                </span>
                {a.label}
              </button>
            );
          })}
        </div>
      </div>
      <div>
        {!compact && (
          <p className="label" id="mode-label">
            Mode
          </p>
        )}
        <div
          className="inline-flex rounded border border-line bg-surface p-1"
          role="group"
          aria-labelledby={compact ? undefined : "mode-label"}
          aria-label={compact ? "Mode" : undefined}
        >
          {MODES.map((m) => {
            const Icon = MODE_ICONS[m.key];
            const active = m.key === mode;
            return (
              <button
                key={m.key}
                type="button"
                aria-pressed={active}
                onClick={() => onMode(m.key)}
                className={`inline-flex items-center gap-1.5 rounded px-3 py-1.5 text-xs font-medium transition ${
                  active ? "bg-accent text-accent-ink" : "text-muted hover:text-ink"
                }`}
              >
                <Icon size={13} aria-hidden />
                {m.label}
              </button>
            );
          })}
        </div>
      </div>
    </div>
  );
}
