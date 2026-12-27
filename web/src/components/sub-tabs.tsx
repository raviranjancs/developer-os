"use client";

/**
 * Internal sub-navigation for a dashboard module tab (Phase 10).
 * Client-state only — each module page owns its active sub-tab.
 */
export function SubTabs<T extends string>({
  label,
  tabs,
  active,
  onChange,
}: {
  label: string;
  tabs: { id: T; label: string }[];
  active: T;
  onChange: (id: T) => void;
}) {
  return (
    <div
      role="tablist"
      aria-label={label}
      className="flex gap-1 overflow-x-auto border-b border-line pb-px"
    >
      {tabs.map((tab) => (
        <button
          key={tab.id}
          type="button"
          role="tab"
          aria-selected={active === tab.id}
          onClick={() => onChange(tab.id)}
          className={`-mb-px shrink-0 whitespace-nowrap rounded-t-md border px-4 py-2 text-[13px] font-medium transition-colors ${
            active === tab.id
              ? "border-sky-500/30 border-b-transparent bg-sky-500/10 text-sky-400"
              : "border-transparent text-slate-400 hover:bg-[#141822] hover:text-slate-200"
          }`}
        >
          {tab.label}
        </button>
      ))}
    </div>
  );
}
