"use client";

import { useEffect, useState, type FormEvent } from "react";
import { Bot, KeyRound, Trash2 } from "lucide-react";
import { aiApi, aiConfigApi, type AiConfig, type AiUsage } from "@/lib/api";
import { Alert, Field, PageHeading, Spinner } from "@/components/ui";

/**
 * Phase 13 — legacy AI Assistant Config: the owner configures the
 * Ask-AI assistant on their public page (enabled, system prompt,
 * model, temperature, max tokens) via /me/ai-config. The BYOK key
 * uses the existing /me/ai/key endpoints; without a platform key or
 * a BYOK key the public assistant honestly reports unavailable.
 */
export default function AiConfigPage() {
  const [config, setConfig] = useState<AiConfig | null>(null);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const [usage, setUsage] = useState<AiUsage | null>(null);
  const [usageError, setUsageError] = useState<string | null>(null);
  const [apiKey, setApiKey] = useState("");
  const [keyBusy, setKeyBusy] = useState(false);
  const [keyError, setKeyError] = useState<string | null>(null);
  const [keyNotice, setKeyNotice] = useState<string | null>(null);

  useEffect(() => {
    aiConfigApi
      .get()
      .then((data) =>
        setConfig({
          enabled: Boolean(data.enabled),
          systemPrompt: data.systemPrompt ?? "",
          modelName: data.modelName ?? "",
          temperature: data.temperature ?? 0.7,
          maxTokens: data.maxTokens ?? 1024,
        }),
      )
      .catch((e: unknown) =>
        setLoadError(e instanceof Error ? e.message : "Could not load AI Assistant Config."),
      );
    aiApi
      .usage()
      .then(setUsage)
      .catch((e: unknown) =>
        setUsageError(e instanceof Error ? e.message : "Could not load AI key status."),
      );
  }, []);

  async function onSave(e: FormEvent) {
    e.preventDefault();
    if (!config) return;
    setSaving(true);
    setError(null);
    setNotice(null);
    try {
      const saved = await aiConfigApi.save({
        enabled: config.enabled,
        systemPrompt: config.systemPrompt?.trim() || null,
        modelName: config.modelName?.trim() || null,
        temperature: config.temperature,
        maxTokens: config.maxTokens,
      });
      setConfig({
        enabled: Boolean(saved.enabled),
        systemPrompt: saved.systemPrompt ?? "",
        modelName: saved.modelName ?? "",
        temperature: saved.temperature ?? config.temperature,
        maxTokens: saved.maxTokens ?? config.maxTokens,
      });
      setNotice("AI Assistant Config saved.");
    } catch (err) {
      setError(err instanceof Error ? err.message : "Could not save AI Assistant Config.");
    } finally {
      setSaving(false);
    }
  }

  async function saveKey(e: FormEvent) {
    e.preventDefault();
    if (!apiKey.trim()) return;
    setKeyBusy(true);
    setKeyError(null);
    setKeyNotice(null);
    try {
      setUsage(await aiApi.putKey(apiKey.trim()));
      setApiKey("");
      setKeyNotice("Your API key is saved (encrypted) and will be used for the assistant.");
    } catch (err) {
      setKeyError(err instanceof Error ? err.message : "Could not save your API key.");
    } finally {
      setKeyBusy(false);
    }
  }

  async function deleteKey() {
    setKeyBusy(true);
    setKeyError(null);
    setKeyNotice(null);
    try {
      setUsage(await aiApi.deleteKey());
      setKeyNotice("Your API key was removed.");
    } catch (err) {
      setKeyError(err instanceof Error ? err.message : "Could not remove your API key.");
    } finally {
      setKeyBusy(false);
    }
  }

  const hasKey = Boolean(usage?.configured || usage?.byokConfigured);

  return (
    <div className="space-y-10">
      <PageHeading
        eyebrow="Admin Panel"
        title="AI Assistant Config"
        description="Configure the Ask-AI assistant visitors can use on your public page. It answers from your published content only."
      />

      {loadError ? (
        <Alert kind="error">{loadError}</Alert>
      ) : !config ? (
        <Spinner label="Loading AI Assistant Config…" />
      ) : (
        <form onSubmit={onSave} className="card space-y-5 p-5 sm:p-6">
          {error && <Alert kind="error">{error}</Alert>}
          {notice && <Alert kind="success">{notice}</Alert>}

          <label htmlFor="aiEnabled" className="flex cursor-pointer items-center gap-2.5 text-sm font-medium">
            <input
              id="aiEnabled"
              type="checkbox"
              checked={config.enabled}
              onChange={(e) => setConfig({ ...config, enabled: e.target.checked })}
              className="h-4 w-4 accent-[rgb(var(--accent))]"
            />
            <Bot size={16} aria-hidden className="text-accent" />
            Enable Ask-AI assistant on my public page
          </label>
          {!hasKey && usage && (
            <p className="rounded border border-accent/40 bg-accent-soft px-3.5 py-3 text-sm leading-relaxed text-muted">
              No AI key is configured yet — the assistant will tell visitors it is
              unavailable until a platform key is set or you add your own key below.
            </p>
          )}

          <Field
            label="System prompt"
            htmlFor="systemPrompt"
            hint="Instructions for the assistant's tone and scope. It still answers only from your published page."
          >
            <textarea
              id="systemPrompt"
              rows={5}
              value={config.systemPrompt ?? ""}
              onChange={(e) => setConfig({ ...config, systemPrompt: e.target.value })}
              className="input resize-y"
              placeholder="You are the assistant for my portfolio. Answer briefly and only from the published content…"
            />
          </Field>

          <div className="grid gap-4 sm:grid-cols-3">
            <Field label="Model" htmlFor="modelName" hint="Leave blank for the platform default.">
              <input
                id="modelName"
                value={config.modelName ?? ""}
                onChange={(e) => setConfig({ ...config, modelName: e.target.value })}
                className="input font-mono text-[13px]"
                placeholder="gemini-…"
                autoComplete="off"
              />
            </Field>
            <Field label="Temperature" htmlFor="temperature" hint="0 = precise, 2 = creative.">
              <input
                id="temperature"
                type="number"
                min={0}
                max={2}
                step={0.1}
                value={config.temperature ?? ""}
                onChange={(e) =>
                  setConfig({
                    ...config,
                    temperature: e.target.value === "" ? null : Number(e.target.value),
                  })
                }
                className="input"
              />
            </Field>
            <Field label="Max tokens" htmlFor="maxTokens" hint="Longest answer the assistant may give.">
              <input
                id="maxTokens"
                type="number"
                min={1}
                step={1}
                value={config.maxTokens ?? ""}
                onChange={(e) =>
                  setConfig({
                    ...config,
                    maxTokens: e.target.value === "" ? null : Number(e.target.value),
                  })
                }
                className="input"
              />
            </Field>
          </div>

          <button type="submit" className="btn-primary" disabled={saving}>
            {saving ? "Saving…" : "Save AI Assistant Config"}
          </button>
        </form>
      )}

      <section aria-label="Your AI API key" className="card space-y-4 p-5 sm:p-6">
        <h2 className="flex items-center gap-2 font-serif text-2xl tracking-tight">
          <KeyRound size={20} aria-hidden className="text-accent" /> Your API key (BYOK)
        </h2>
        {usageError ? (
          <Alert kind="error">{usageError}</Alert>
        ) : !usage ? (
          <Spinner label="Loading AI key status…" />
        ) : (
          <>
            <p className="text-sm leading-relaxed text-muted">
              {usage.byokConfigured
                ? `Your own key is saved${usage.byokMasked ? ` (${usage.byokMasked})` : ""} and powers the assistant.`
                : usage.configured
                  ? "A platform AI key is configured, so the assistant works without your own key. Add one to run it on your own quota instead."
                  : "No platform AI key is configured. Add your own provider key so the assistant can answer; it is stored encrypted and never shown again."}
            </p>
            {keyError && <Alert kind="error">{keyError}</Alert>}
            {keyNotice && <Alert kind="success">{keyNotice}</Alert>}
            <form onSubmit={saveKey} className="flex flex-wrap items-end gap-3">
              <div className="min-w-64 flex-1">
                <Field label={usage.byokConfigured ? "Replace API key" : "API key"} htmlFor="byokKey">
                  <input
                    id="byokKey"
                    type="password"
                    autoComplete="off"
                    value={apiKey}
                    onChange={(e) => setApiKey(e.target.value)}
                    className="input font-mono text-[13px]"
                    placeholder="Paste your provider API key"
                  />
                </Field>
              </div>
              <button type="submit" className="btn-primary" disabled={keyBusy || !apiKey.trim()}>
                {keyBusy ? "Saving…" : "Save key"}
              </button>
              {usage.byokConfigured && (
                <button
                  type="button"
                  onClick={() => void deleteKey()}
                  disabled={keyBusy}
                  className="btn-ghost text-danger hover:border-danger/50"
                >
                  <Trash2 size={15} aria-hidden /> Remove key
                </button>
              )}
            </form>
          </>
        )}
      </section>
    </div>
  );
}
