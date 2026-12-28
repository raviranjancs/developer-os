"use client";

import { useEffect, useRef, useState, type FormEvent, type ReactNode } from "react";
import { createPortal } from "react-dom";
import { Bot, RotateCcw, Send, Sparkles, X } from "lucide-react";
import { publicAiApi } from "@/lib/api";

/**
 * Ask-AI on the public page: button in the sticky nav opening a
 * right slide-over drawer. Answers come from
 * POST /api/v1/public/u/{username}/ai/chat and are grounded in the
 * owner's published page; when the owner has not enabled/configured
 * the assistant, the backend's unavailable answer is shown honestly.
 *
 * Phase 20 overflow hardening: every bubble is min-w-0 with
 * overflow-wrap:anywhere so long words/URLs/emails wrap instead of
 * widening the drawer; fenced code blocks scroll horizontally inside
 * the bubble; answers are rendered as React text (never HTML), with
 * http(s) URLs linkified to rel="noopener noreferrer" anchors.
 * This component is lazy-loaded (see lazy-public-widgets.tsx).
 */

interface ChatMessage {
  role: "user" | "assistant";
  text: string;
  unavailable?: boolean;
}

const SUGGESTIONS = [
  "Explain a project",
  "What are the strongest skills?",
  "Summarise the experience",
  "What is the education background?",
  "Is this person available for hire?",
  "How can I make contact?",
] as const;

const URL_PATTERN = /(https?:\/\/[^\s<>()[\]{}"']+)/g;

/** Linkify http(s) URLs in plain text; everything else stays text. */
function renderInline(text: string, keyPrefix: string): ReactNode[] {
  return text.split(URL_PATTERN).map((part, i) => {
    if (/^https?:\/\//i.test(part)) {
      // Trailing sentence punctuation is not part of the URL.
      const match = /^(.*?)([.,;:!?]+)?$/.exec(part);
      const href = match?.[1] ?? part;
      const trailing = match?.[2] ?? "";
      return (
        <span key={`${keyPrefix}-${i}`}>
          <a
            href={href}
            target="_blank"
            rel="noopener noreferrer"
            className="font-medium underline decoration-current/40 underline-offset-2 [overflow-wrap:anywhere] hover:decoration-current"
          >
            {href}
          </a>
          {trailing}
        </span>
      );
    }
    return <span key={`${keyPrefix}-${i}`}>{part}</span>;
  });
}

/**
 * Minimal safe answer renderer: paragraphs, line breaks, and fenced
 * code blocks (scrollable). No markdown HTML, no
 * dangerouslySetInnerHTML — model output is untrusted text.
 */
function AnswerText({ text }: { text: string }) {
  const segments = text.split(/```(?:[a-zA-Z0-9_-]+)?\n?/);
  return (
    <div className="min-w-0 space-y-2 [overflow-wrap:anywhere]">
      {segments.map((segment, i) => {
        if (!segment.trim()) return null;
        const isCode = i % 2 === 1;
        if (isCode) {
          return (
            <pre
              key={i}
              className="max-w-full overflow-x-auto rounded-md bg-black/25 px-3 py-2 font-mono text-xs leading-relaxed"
            >
              <code>{segment.replace(/\n$/, "")}</code>
            </pre>
          );
        }
        return segment
          .split(/\n{2,}/)
          .filter((paragraph) => paragraph.trim())
          .map((paragraph, j) => (
            <p key={`${i}-${j}`} className="min-w-0 whitespace-pre-line [overflow-wrap:anywhere]">
              {renderInline(paragraph.trim(), `${i}-${j}`)}
            </p>
          ));
      })}
    </div>
  );
}

export function AskAi({
  username,
  ownerName,
  rail = false,
  open: controlledOpen,
  onOpenChange,
  hideTrigger = false,
}: {
  username: string;
  ownerName: string;
  rail?: boolean;
  /** Controlled mode (public navbar): drawer mounted once, triggers live in the bar/menus. */
  open?: boolean;
  onOpenChange?: (open: boolean) => void;
  hideTrigger?: boolean;
}) {
  const [uncontrolledOpen, setUncontrolledOpen] = useState(false);
  const open = controlledOpen ?? uncontrolledOpen;
  const setOpen = (next: boolean) => {
    setUncontrolledOpen(next);
    onOpenChange?.(next);
  };
  const [messages, setMessages] = useState<ChatMessage[]>([]);
  const [input, setInput] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [lastQuestion, setLastQuestion] = useState<string | null>(null);
  const [language, setLanguage] = useState<"en" | "hi" | "hinglish">("en");
  const listRef = useRef<HTMLDivElement>(null);
  const inputRef = useRef<HTMLInputElement>(null);

  useEffect(() => {
    listRef.current?.scrollTo({ top: listRef.current.scrollHeight });
  }, [messages, busy, open]);

  useEffect(() => {
    if (!open) return;
    inputRef.current?.focus();
    const prevOverflow = document.body.style.overflow;
    document.body.style.overflow = "hidden";
    const onKey = (e: KeyboardEvent) => {
      if (e.key === "Escape") setOpen(false);
    };
    window.addEventListener("keydown", onKey);
    return () => {
      window.removeEventListener("keydown", onKey);
      document.body.style.overflow = prevOverflow;
    };
  }, [open]);

  async function ask(message: string) {
    const question = message.trim();
    if (!question || busy) return;
    setError(null);
    setLastQuestion(question);
    setMessages((prev) => [...prev, { role: "user", text: question }]);
    setBusy(true);
    try {
      const history = messages
        .filter((m) => !m.unavailable)
        .map((m) => ({ role: m.role, content: m.text }));
      const result = await publicAiApi.chat(username, question, history, language);
      setMessages((prev) => [
        ...prev,
        {
          role: "assistant",
          text:
            result?.answer?.trim() ||
            (result?.available
              ? "I could not produce an answer to that. Try asking about a project, skill or role on this page."
              : "The AI assistant is not available on this page right now — the owner has not enabled it or has not configured an AI key. You can still use the contact section below."),
          unavailable: !result?.available,
        },
      ]);
    } catch (err) {
      setError(
        err instanceof Error
          ? err.message
          : "Could not reach the AI assistant. Check your connection and try again.",
      );
    } finally {
      setBusy(false);
    }
  }

  async function onSend(e: FormEvent) {
    e.preventDefault();
    const message = input;
    setInput("");
    await ask(message);
  }

  const firstName = ownerName.trim().split(/\s+/)[0] || ownerName;

  return (
    <>
      {!hideTrigger && (
      <button
        type="button"
        onClick={() => setOpen(true)}
        aria-expanded={open}
        aria-haspopup="dialog"
        title="Ask AI"
        aria-label="Ask AI"
        className={
          rail
            ? "flex h-10 w-10 shrink-0 items-center justify-center rounded-xl text-muted transition-colors hover:bg-raised hover:text-accent"
            : "inline-flex shrink-0 items-center gap-1.5 rounded-full border border-accent/40 bg-accent/10 px-4 py-2 text-sm font-semibold text-accent transition hover:text-accent"
        }
      >
        <Sparkles size={rail ? 20 : 15} aria-hidden /> {!rail && "Ask AI"}
      </button>
      )}

      {open &&
        createPortal(
          <>
          <button
            type="button"
            aria-label="Close AI assistant"
            onClick={() => setOpen(false)}
            className="fixed inset-0 z-[90] cursor-default bg-black/60 backdrop-blur-sm"
          />
          <aside
            role="dialog"
            aria-modal="true"
            aria-label={`Ask AI about ${ownerName}`}
            className="fixed inset-y-0 right-0 z-[100] flex h-dvh max-h-dvh w-[min(100vw,28rem)] min-w-0 animate-slide-in-right flex-col border-l border-line bg-surface text-ink shadow-2xl"
          >
            <div className="flex h-16 shrink-0 items-center justify-between gap-3 border-b border-line px-5">
              <div className="flex min-w-0 items-center gap-2.5">
                <span className="flex h-8 w-8 shrink-0 items-center justify-center rounded-lg bg-accent text-white">
                  <Bot size={17} aria-hidden />
                </span>
                <div className="min-w-0">
                  <h2 className="text-sm font-semibold text-ink">Ask AI</h2>
                  <p className="truncate text-xs text-faint" title={ownerName}>
                    About {ownerName}
                  </p>
                </div>
              </div>
              <button
                type="button"
                onClick={() => setOpen(false)}
                aria-label="Close AI assistant"
                className="shrink-0 rounded-lg bg-raised p-1.5 text-muted hover:text-ink"
              >
                <X size={16} aria-hidden />
              </button>
            </div>

            <div ref={listRef} className="min-w-0 flex-1 space-y-3 overflow-y-auto overflow-x-hidden p-4">
              <p className="min-w-0 break-words rounded-lg border border-line bg-bg px-3.5 py-3 text-sm leading-relaxed text-muted">
                Ask about {ownerName}&rsquo;s projects, experience, skills, or
                writing. Answers are grounded in this published page only — if
                something is not on the page, the assistant should say so.
              </p>

              {messages.length === 0 && (
                <div className="flex flex-wrap gap-2" aria-label="Suggested questions">
                  {SUGGESTIONS.map((suggestion) => (
                    <button
                      key={suggestion}
                      type="button"
                      disabled={busy}
                      onClick={() => void ask(suggestion)}
                      className="max-w-full break-words rounded-full border border-accent/40 bg-accent/10 px-3 py-1.5 text-left text-xs font-medium text-accent transition hover:bg-accent/20 disabled:opacity-50"
                    >
                      {suggestion}
                    </button>
                  ))}
                </div>
              )}

              {messages.map((message, index) => (
                <div
                  key={index}
                  className={`min-w-0 max-w-[85%] break-words rounded-lg px-3.5 py-2.5 text-sm leading-relaxed [overflow-wrap:anywhere] ${
                    message.role === "user"
                      ? "ml-auto whitespace-pre-line bg-accent text-white"
                      : message.unavailable
                        ? "border border-amber-500/30 bg-amber-500/10 text-amber-700 dark:text-amber-200"
                        : "border border-line bg-raised text-ink"
                  }`}
                >
                  {message.role === "assistant" ? (
                    <AnswerText text={message.text} />
                  ) : (
                    message.text
                  )}
                </div>
              ))}

              {busy && (
                <p className="flex items-center gap-2 text-sm text-faint" role="status">
                  <span className="flex gap-1" aria-hidden>
                    <span className="h-1.5 w-1.5 animate-pulse rounded-full bg-accent" />
                    <span className="h-1.5 w-1.5 animate-pulse rounded-full bg-accent [animation-delay:150ms]" />
                    <span className="h-1.5 w-1.5 animate-pulse rounded-full bg-accent [animation-delay:300ms]" />
                  </span>
                  Thinking…
                </p>
              )}
              {error && (
                <div
                  role="alert"
                  className="min-w-0 break-words rounded-lg border border-rose-500/30 bg-rose-500/10 px-3.5 py-3 text-sm leading-relaxed text-rose-700 [overflow-wrap:anywhere] dark:text-rose-300"
                >
                  <p>{error}</p>
                  {lastQuestion && !busy && (
                    <button
                      type="button"
                      onClick={() => void ask(lastQuestion)}
                      className="mt-2 inline-flex items-center gap-1.5 rounded-md border border-rose-500/40 px-2.5 py-1 text-xs font-semibold transition hover:bg-rose-500/10"
                    >
                      <RotateCcw size={12} aria-hidden /> Retry question
                    </button>
                  )}
                </div>
              )}
            </div>

            {messages.length > 0 && (
              <div className="flex shrink-0 gap-2 overflow-x-auto border-t border-line px-4 pt-3 [scrollbar-width:none] [&::-webkit-scrollbar]:hidden">
                {SUGGESTIONS.map((suggestion) => (
                  <button
                    key={suggestion}
                    type="button"
                    disabled={busy}
                    onClick={() => void ask(suggestion)}
                    className="shrink-0 whitespace-nowrap rounded-full border border-line bg-bg px-3 py-1.5 text-xs font-medium text-muted transition hover:border-accent/40 hover:text-accent disabled:opacity-50"
                  >
                    {suggestion}
                  </button>
                ))}
              </div>
            )}

            <div className="flex shrink-0 items-center gap-2 border-t border-line px-4 pt-3" role="group" aria-label="Reply language">
              <span className="text-xs text-faint">Reply in</span>
              {([["en", "English"], ["hi", "Hindi"], ["hinglish", "Hinglish"]] as const).map(([value, label]) => (
                <button key={value} type="button" onClick={() => setLanguage(value)} aria-pressed={language === value}
                  className={`rounded-full border px-3 py-1 text-xs font-medium transition ${language === value ? "border-accent/50 bg-accent/10 text-accent" : "border-line text-muted hover:text-ink"}`}>
                  {label}
                </button>
              ))}
            </div>
            <form
              onSubmit={onSend}
              className="flex shrink-0 items-center gap-2 border-t border-line p-4"
            >
              <label htmlFor="ask-ai-input" className="sr-only">
                Ask a question about {ownerName}
              </label>
              <input
                ref={inputRef}
                id="ask-ai-input"
                value={input}
                onChange={(e) => setInput(e.target.value)}
                placeholder={`Ask about ${firstName}…`}
                autoComplete="off"
                maxLength={1000}
                className="min-w-0 flex-1 rounded-lg border border-line bg-raised px-3.5 py-2.5 text-sm text-ink placeholder:text-faint focus:border-accent/50 focus:outline-none"
              />
              <button
                type="submit"
                disabled={busy || !input.trim()}
                aria-label="Send question"
                className="shrink-0 rounded-lg bg-accent p-2.5 text-white transition hover:brightness-110 disabled:opacity-50"
              >
                <Send size={16} aria-hidden />
              </button>
            </form>
          </aside>
          </>,
          document.body,
        )}
    </>
  );
}
