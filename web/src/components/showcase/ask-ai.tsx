"use client";

import { useEffect, useRef, useState, type FormEvent } from "react";
import { Bot, Send, Sparkles, X } from "lucide-react";
import { publicAiApi } from "@/lib/api";

/**
 * Phase 13 — legacy Ask-AI on the public page: button in the sticky
 * nav opening a right slide-over drawer. Answers come from
 * POST /api/v1/public/u/{username}/ai/chat and are grounded in the
 * owner's published page; when the owner has not enabled/configured
 * the assistant, the backend's unavailable answer is shown honestly.
 */

interface ChatMessage {
  role: "user" | "assistant";
  text: string;
  unavailable?: boolean;
}

export function AskAi({ username, ownerName, rail = false }: { username: string; ownerName: string; rail?: boolean }) {
  const [open, setOpen] = useState(false);
  const [messages, setMessages] = useState<ChatMessage[]>([]);
  const [input, setInput] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const listRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    listRef.current?.scrollTo({ top: listRef.current.scrollHeight });
  }, [messages, busy, open]);

  async function onSend(e: FormEvent) {
    e.preventDefault();
    const message = input.trim();
    if (!message || busy) return;
    setInput("");
    setError(null);
    setMessages((prev) => [...prev, { role: "user", text: message }]);
    setBusy(true);
    try {
      const result = await publicAiApi.chat(username, message);
      setMessages((prev) => [
        ...prev,
        {
          role: "assistant",
          text:
            result?.answer?.trim() ||
            (result?.available
              ? "I could not produce an answer to that."
              : "The AI assistant is not available on this page right now."),
          unavailable: !result?.available,
        },
      ]);
    } catch (err) {
      setError(err instanceof Error ? err.message : "Could not reach the AI assistant.");
    } finally {
      setBusy(false);
    }
  }

  return (
    <>
      <button
        type="button"
        onClick={() => setOpen(true)}
        aria-expanded={open}
        title="Ask AI"
        aria-label="Ask AI"
        className={
          rail
            ? "flex h-10 w-10 items-center justify-center rounded-xl text-slate-400 transition-colors hover:bg-[#161924] hover:text-indigo-300"
            : "inline-flex items-center gap-1.5 rounded-full border border-indigo-500/40 bg-indigo-500/10 px-4 py-2 text-sm font-semibold text-indigo-300 transition hover:bg-indigo-500/20 hover:text-indigo-200"
        }
      >
        <Sparkles size={rail ? 20 : 15} aria-hidden /> {!rail && "Ask AI"}
      </button>

      {open && (
        <>
          <button
            type="button"
            aria-label="Close AI assistant"
            onClick={() => setOpen(false)}
            className="fixed inset-0 z-40 cursor-default bg-black/60 backdrop-blur-sm"
          />
          <aside
            aria-label={`Ask AI about ${ownerName}`}
            className="fixed inset-y-0 right-0 z-50 flex w-full max-w-md flex-col border-l border-[#232938] bg-[#0f0f1a] shadow-2xl"
          >
            <div className="flex h-16 shrink-0 items-center justify-between border-b border-[#232938] px-5">
              <div className="flex items-center gap-2.5">
                <span className="flex h-8 w-8 items-center justify-center rounded-lg bg-indigo-600 text-white">
                  <Bot size={17} aria-hidden />
                </span>
                <div>
                  <h2 className="text-sm font-semibold text-slate-100">Ask AI</h2>
                  <p className="text-xs text-slate-500">About {ownerName}</p>
                </div>
              </div>
              <button
                type="button"
                onClick={() => setOpen(false)}
                aria-label="Close AI assistant"
                className="rounded-lg bg-[#1f2430] p-1.5 text-slate-400 hover:text-slate-100"
              >
                <X size={16} aria-hidden />
              </button>
            </div>

            <div ref={listRef} className="flex-1 space-y-3 overflow-y-auto p-4">
              <p className="rounded-lg border border-[#232938] bg-[#12121f] px-3.5 py-3 text-sm leading-relaxed text-slate-400">
                Ask about {ownerName}&rsquo;s projects, experience, skills, or
                writing. Answers are grounded in this published page only — if
                something is not on the page, the assistant should say so.
              </p>
              {messages.map((message, index) => (
                <div
                  key={index}
                  className={`max-w-[85%] whitespace-pre-line rounded-lg px-3.5 py-2.5 text-sm leading-relaxed ${
                    message.role === "user"
                      ? "ml-auto bg-indigo-600 text-white"
                      : message.unavailable
                        ? "border border-amber-500/30 bg-amber-500/10 text-amber-200"
                        : "border border-[#232938] bg-[#161924] text-slate-200"
                  }`}
                >
                  {message.text}
                </div>
              ))}
              {busy && (
                <p className="text-sm text-slate-500" role="status">
                  Thinking…
                </p>
              )}
              {error && (
                <p
                  role="alert"
                  className="rounded-lg border border-rose-500/30 bg-rose-500/10 px-3.5 py-3 text-sm leading-relaxed text-rose-300"
                >
                  {error}
                </p>
              )}
            </div>

            <form
              onSubmit={onSend}
              className="flex shrink-0 items-center gap-2 border-t border-[#232938] p-4"
            >
              <label htmlFor="ask-ai-input" className="sr-only">
                Ask a question about {ownerName}
              </label>
              <input
                id="ask-ai-input"
                value={input}
                onChange={(e) => setInput(e.target.value)}
                placeholder={`Ask about ${ownerName.split(/\s+/)[0]}…`}
                autoComplete="off"
                className="min-w-0 flex-1 rounded-lg border border-[#232938] bg-[#161924] px-3.5 py-2.5 text-sm text-slate-100 placeholder:text-slate-500 focus:border-indigo-500/50 focus:outline-none"
              />
              <button
                type="submit"
                disabled={busy || !input.trim()}
                aria-label="Send question"
                className="shrink-0 rounded-lg bg-indigo-600 p-2.5 text-white transition hover:bg-indigo-500 disabled:opacity-50"
              >
                <Send size={16} aria-hidden />
              </button>
            </form>
          </aside>
        </>
      )}
    </>
  );
}
