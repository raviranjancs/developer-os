"use client";

import { useEffect, useRef, type RefObject } from "react";

/**
 * Modal-dialog keyboard behaviour for the hand-rolled dialogs
 * (checkout, delete confirmation):
 *  - moves focus into the dialog on open (first focusable element,
 *    which callers order as the safe/close action),
 *  - traps Tab / Shift+Tab inside the dialog while it is open,
 *  - closes on Escape (unless `closeDisabled`, e.g. mid-request),
 *  - returns focus to the element that opened the dialog on close.
 * Attach the returned ref to the dialog container element.
 */
export function useDialog<T extends HTMLElement>({
  onClose,
  closeDisabled = false,
}: {
  onClose: () => void;
  closeDisabled?: boolean;
}): RefObject<T | null> {
  const ref = useRef<T>(null);
  const closeRef = useRef(onClose);
  closeRef.current = onClose;
  const disabledRef = useRef(closeDisabled);
  disabledRef.current = closeDisabled;

  useEffect(() => {
    const container = ref.current;
    const previouslyFocused =
      document.activeElement instanceof HTMLElement ? document.activeElement : null;

    const focusable = () =>
      container
        ? Array.from(
            container.querySelectorAll<HTMLElement>(
              'a[href], button:not([disabled]), input:not([disabled]), select:not([disabled]), textarea:not([disabled]), [tabindex]:not([tabindex="-1"])',
            ),
          ).filter((el) => el.offsetParent !== null || el === document.activeElement)
        : [];

    focusable()[0]?.focus();

    function onKeyDown(event: KeyboardEvent) {
      if (event.key === "Escape") {
        if (!disabledRef.current) {
          event.preventDefault();
          closeRef.current();
        }
        return;
      }
      if (event.key !== "Tab") return;
      const items = focusable();
      if (items.length === 0) return;
      const first = items[0];
      const last = items[items.length - 1];
      if (event.shiftKey && document.activeElement === first) {
        event.preventDefault();
        last.focus();
      } else if (!event.shiftKey && document.activeElement === last) {
        event.preventDefault();
        first.focus();
      }
    }

    document.addEventListener("keydown", onKeyDown, true);
    return () => {
      document.removeEventListener("keydown", onKeyDown, true);
      previouslyFocused?.focus();
    };
    // Mount-only: onClose/closeDisabled are read through refs.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  return ref;
}
