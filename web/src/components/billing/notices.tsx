"use client";

import { CreditCard, FlaskConical } from "lucide-react";

/** Shown whenever the backend reports sandbox billing. Never ambiguous. */
export function SandboxBanner() {
  return (
    <div
      role="note"
      className="flex items-start gap-2.5 rounded border border-accent/40 bg-accent-soft px-4 py-3 text-sm leading-relaxed text-ink"
    >
      <FlaskConical size={16} className="mt-0.5 shrink-0 text-accent" aria-hidden />
      <span>
        <strong className="font-semibold">Sandbox mode — no real money.</strong>{" "}
        Payments are simulated end-to-end (including the webhook that grants
        access), so you can test buying and subscribing without being charged.
      </span>
    </div>
  );
}

/** Shown when no payment provider is configured on the backend. */
export function PaymentsNotConfiguredNotice() {
  return (
    <div
      role="note"
      className="flex items-start gap-2.5 rounded border border-line bg-surface px-4 py-3 text-sm leading-relaxed text-muted"
    >
      <CreditCard size={16} className="mt-0.5 shrink-0 text-accent" aria-hidden />
      <span>
        <strong className="font-semibold text-ink">
          Payments are not configured yet.
        </strong>{" "}
        Premium templates can be previewed with your own data, but buying and
        subscribing stay disabled until a payment provider is connected.
        Nothing will be charged.
      </span>
    </div>
  );
}
