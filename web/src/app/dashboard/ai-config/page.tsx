"use client";

import { useEffect, useMemo, useState, type FormEvent } from "react";
import { Bot, CheckCircle2, Eye, EyeOff, KeyRound, PlugZap, Trash2, XCircle } from "lucide-react";
import {
  aiApi,
  aiConfigApi,
  type AiConfig,
  type AiProvider,
  type AiUsage,
} from "@/lib/api";
import { Alert, Field, PageHeading, Spinner } from "@/components/ui";

/**
 * Phase 20 — AI Assistant Config with BYOK provider selection.
 *
 * One form over GET/PUT /api/v1/me/ai-config (provider, model,
 * baseUrl, enabled, system prompt, temperature, max tokens) plus a
 * write-only API key: the stored key is never returned or prefilled,
 * only its configured state (hasApiKey/keyConfigured, falling back to
 * the legacy /me/ai/usage byok flags). A typed key is sent only on
 * save/test, kept only in component state, and cleared after save —
 * never in localStorage. Test uses POST /api/v1/me/ai-config/test
 * with the unsaved values. See docs/PHASE20-FRONTEND-NOTES.md.
 */

const PROVIDERS: { value: AiProvider; label: string; keyHint: string; models: string[] }[] = [
  {
    value: "GEMINI",
    label: "Google Gemini",
    keyHint: "Key from Google AI Studio.",
    models: ["gemini-2.5-flash", "gemini-2.5-pro", "gemini-2.0-flash"],
  },
  {
    value: "OPENAI",
    label: "OpenAI",
    keyHint: "Key from platform.openai.com.",
    models: ["gpt-4o-mini", "gpt-4o", "gpt-4.1-mini"],
  },
  {
    value: "ANTHROPIC",
    label: "Anthropic Claude",
    keyHint: "Key from console.anthropic.com.",
    models: ["claude-sonnet-4-5", "claude-haiku-4-5", "claude-3-5-sonnet-latest"],
  },
  {
    value: "OPENROUTER",
    label: "OpenRouter",
    keyHint: "Key from openrouter.ai; model ids look like vendor/model.",
    models: [
      "openai/gpt-4o-mini",
      "anthropic/claude-sonnet-4.5",
      "google/gemini-2.5-flash",
      "meta-llama/llama-3.3-70b-instruct",
    ],
  },
  {
    value: "CUSTOM",
    label: "Custom (OpenAI-compatible)",
    keyHint: "Any OpenAI-compatible endpoint — give its https base URL and model id.",
    models: [],
  },
];

const CUSTOM_MODEL = "__custom__";

function normalizeProvider(raw: string | null | undefined): AiProvider {
  const upper = (raw ?? "").trim().toUpperCase();
  return (PROVIDERS.some((p) => p.value === upper) ? upper : "GEMINI") as AiProvider;
}

/** https required; plain http only for a local dev endpoint. */
function validateBaseUrl(raw: string): string | null {
  const value = raw.trim();
  if (!value) return "Enter the base URL for your custom provider, e.g. https://api.example.com/v1.";
  let url: URL;
  try {
    url = new URL(value);
  } catch {
    return "That base URL is not a valid URL — include https://, e.g. https://api.example.com/v1.";
  }
  const isLocal = ["localhost", "127.0.0.1", "[::1]"].includes(url.hostname);
  if (url.protocol !== "https:" && !(url.protocol === "http:" && isLocal)) {
    return "The base URL must start with https:// so your API key is never sent in plain text (http://localhost is allowed for local testing).";
  }
  if (url.username || url.password) return "Remove the username/password from the base URL — the API key field is used for auth.";
  return null;
}

interface FormState {
  enabled: boolean;
  provider: AiProvider;
  model: string;
  baseUrl: string;
  systemPrompt: string;
  temperature: number | null;
  maxTokens: number | null;
}

function fromConfig(data: AiConfig): FormState {
  return {
    enabled: Boolean(data.enabled),
    provider: normalizeProvider(data.provider),
    model: (data.model ?? data.modelName ?? "").trim(),
    baseUrl: data.baseUrl ?? "",
    systemPrompt: data.systemPrompt ?? "",
    temperature: data.temperature ?? 0.7,
    maxTokens: data.maxTokens ?? 1024,
  };
}

export default function AiConfigPage() {
  const [form, setForm] = useState<FormState | null>(null);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const [usage, setUsage] = useState<AiUsage | null>(null);
  const [configHasKey, setConfigHasKey] = useState<boolean | null>(null);
  const [maskedKey, setMaskedKey] = useState<string | null>(null);
  const [platformConfigured, setPlatformConfigured] = useState(false);
  const [apiKey, setApiKey] = useState("");
  const [showKey, setShowKey] = useState(false);
  const [removeKey, setRemoveKey] = useState(false);
  const [customModel, setCustomModel] = useState(false);

  const [testing, setTesting] = useState(false);
  const [testResult, setTestResult] = useState<{ ok: boolean; message: string } | null>(null);

  useEffect(() => {
    aiConfigApi
      .get()
      .then((data) => {
        const next = fromConfig(data);
        setForm(next);
        const presets = PROVIDERS.find((p) => p.value === next.provider)?.models ?? [];
        setCustomModel(next.model !== "" && !presets.includes(next.model));
        setConfigHasKey(
          typeof data.hasApiKey === "boolean"
            ? data.hasApiKey
            : typeof data.keyConfigured === "boolean"
              ? data.keyConfigured
              : null,
        );
        setMaskedKey(data.apiKeyMasked ?? data.maskedApiKey ?? null);
        setPlatformConfigured(Boolean(data.platformConfigured));
      })
      .catch((e: unknown) =>
        setLoadError(e instanceof Error ? e.message : "Could not load AI Assistant Config."),
      );
    // Legacy status (platform key / masked BYOK key); failure only
    // hides that hint, it must not block the config form.
    aiApi.usage().then(setUsage).catch(() => setUsage(null));
  }, []);

  const providerInfo = useMemo(
    () => PROVIDERS.find((p) => p.value === form?.provider) ?? PROVIDERS[0],
    [form?.provider],
  );
  const hasStoredKey = configHasKey ?? Boolean(usage?.byokConfigured);
  const masked = maskedKey ?? usage?.byokMasked ?? null;
  const typedKey = apiKey.trim();

  function patch(next: Partial<FormState>) {
    setForm((f) => (f ? { ...f, ...next } : f));
    setTestResult(null);
  }

  function onProviderChange(provider: AiProvider) {
    const presets = PROVIDERS.find((p) => p.value === provider)?.models ?? [];
    setCustomModel(false);
    patch({ provider, model: presets[0] ?? "" });
  }

  /** Shared client validation for save + test; returns an error or null. */
  function validate(): string | null {
    if (!form) return "AI Assistant Config is still loading.";
    if (form.provider === "CUSTOM") {
      const baseError = validateBaseUrl(form.baseUrl);
      if (baseError) return baseError;
      if (!form.model.trim()) return "Enter the model id your custom endpoint serves.";
    }
    if (form.temperature != null && (form.temperature < 0 || form.temperature > 2)) {
      return "Temperature must be between 0 and 2.";
    }
    if (form.maxTokens != null && (!Number.isInteger(form.maxTokens) || form.maxTokens < 1)) {
      return "Max tokens must be a whole number of at least 1.";
    }
    return null;
  }

  async function onTest() {
    if (!form || testing) return;
    const invalid = validate();
    if (invalid) {
      setTestResult({ ok: false, message: invalid });
      return;
    }
    if (!typedKey && !hasStoredKey && !usage?.configured && !platformConfigured) {
      setTestResult({
        ok: false,
        message: "No API key to test with — paste your provider key above, or save one first.",
      });
      return;
    }
    setTesting(true);
    setTestResult(null);
    try {
      const result = await aiConfigApi.test({
        provider: form.provider,
        model: form.model.trim() || null,
        baseUrl: form.provider === "CUSTOM" ? form.baseUrl.trim() : null,
        ...(typedKey ? { apiKey: typedKey } : {}),
      });
      const ok = result?.ok ?? result?.success ?? result?.available ?? true;
      setTestResult({
        ok,
        message:
          result?.message?.trim() ||
          (ok
            ? `Connection works${result?.model ? ` — ${result.model}` : ""}${result?.latencyMs != null ? ` (${result.latencyMs} ms)` : ""}.`
            : "The provider rejected the connection. Check the key, model and base URL."),
      });
    } catch (err) {
      setTestResult({
        ok: false,
        message:
          err instanceof Error
            ? err.message
            : "Could not reach the test endpoint. Your saved config was not changed.",
      });
    } finally {
      setTesting(false);
    }
  }

  async function onSave(e: FormEvent) {
    e.preventDefault();
    if (!form || saving) return;
    const invalid = validate();
    if (invalid) {
      setError(invalid);
      return;
    }
    setSaving(true);
    setError(null);
    setNotice(null);
    try {
      const model = form.model.trim() || null;
      const saved = await aiConfigApi.save({
        enabled: form.enabled,
        provider: form.provider,
        model,
        // Legacy mirror so an older backend keeps the model too.
        modelName: model,
        baseUrl: form.provider === "CUSTOM" ? form.baseUrl.trim() : null,
        systemPrompt: form.systemPrompt.trim() || null,
        temperature: form.temperature,
        maxTokens: form.maxTokens,
        // Write-only key: sent only when typed; removal is explicit.
        ...(typedKey ? { apiKey: typedKey } : {}),
        ...(removeKey && !typedKey ? { removeApiKey: true } : {}),
      });
      setForm(fromConfig(saved));
      const presets =
        PROVIDERS.find((p) => p.value === normalizeProvider(saved.provider))?.models ?? [];
      const savedModel = (saved.model ?? saved.modelName ?? "").trim();
      setCustomModel(savedModel !== "" && !presets.includes(savedModel));
      setConfigHasKey(
        typeof saved.hasApiKey === "boolean"
          ? saved.hasApiKey
          : typeof saved.keyConfigured === "boolean"
            ? saved.keyConfigured
            : typedKey
              ? true
              : removeKey
                ? false
                : configHasKey,
      );
      setMaskedKey(saved.apiKeyMasked ?? saved.maskedApiKey ?? (removeKey ? null : maskedKey));
      setApiKey("");
      setShowKey(false);
      setRemoveKey(false);
      setNotice(
        removeKey && !typedKey
          ? "AI Assistant Config saved and your stored API key was removed."
          : typedKey
            ? "AI Assistant Config saved. Your API key is stored encrypted and will not be shown again."
            : "AI Assistant Config saved.",
      );
      aiApi.usage().then(setUsage).catch(() => undefined);
    } catch (err) {
      setError(err instanceof Error ? err.message : "Could not save AI Assistant Config.");
    } finally {
      setSaving(false);
    }
  }

  return (
    <div className="min-w-0 space-y-10">
      <PageHeading
        eyebrow="Admin Panel"
        title="AI Assistant Config"
        description="Configure the Ask-AI assistant visitors can use on your public page. It answers from your published content only, on the provider and key you choose."
      />

      {loadError ? (
        <Alert kind="error">{loadError}</Alert>
      ) : !form ? (
        <Spinner label="Loading AI Assistant Config…" />
      ) : (
        <form onSubmit={onSave} className="card min-w-0 space-y-5 p-5 sm:p-6">
          {error && <Alert kind="error">{error}</Alert>}
          {notice && <Alert kind="success">{notice}</Alert>}

          <label htmlFor="aiEnabled" className="flex cursor-pointer items-center gap-2.5 text-sm font-medium">
            <input
              id="aiEnabled"
              type="checkbox"
              checked={form.enabled}
              onChange={(e) => patch({ enabled: e.target.checked })}
              className="h-4 w-4 shrink-0 accent-[rgb(var(--accent))]"
            />
            <Bot size={16} aria-hidden className="shrink-0 text-accent" />
            <span className="min-w-0 break-words">Enable Ask-AI assistant on my public page</span>
          </label>
          {!hasStoredKey && !usage?.configured && !platformConfigured && (
            <p className="break-words rounded border border-accent/40 bg-accent-soft px-3.5 py-3 text-sm leading-relaxed text-muted">
              No AI key is configured yet — the assistant will tell visitors it is
              unavailable until a platform key is set or you add your own key below.
            </p>
          )}

          <div className="grid min-w-0 gap-4 sm:grid-cols-2">
            <Field label="Provider" htmlFor="aiProvider" hint={providerInfo.keyHint}>
              <select
                id="aiProvider"
                value={form.provider}
                onChange={(e) => onProviderChange(e.target.value as AiProvider)}
                className="input min-w-0"
              >
                {PROVIDERS.map((p) => (
                  <option key={p.value} value={p.value}>
                    {p.label}
                  </option>
                ))}
              </select>
            </Field>

            <Field
              label="Model"
              htmlFor="aiModel"
              hint={
                form.provider === "CUSTOM"
                  ? "The exact model id your endpoint serves."
                  : "Pick a preset or choose Custom model… to type any model id."
              }
            >
              {form.provider === "CUSTOM" || customModel ? (
                <div className="flex min-w-0 gap-2">
                  <input
                    id="aiModel"
                    value={form.model}
                    onChange={(e) => patch({ model: e.target.value })}
                    className="input min-w-0 flex-1 font-mono text-[13px]"
                    maxLength={100}
                    placeholder={form.provider === "CUSTOM" ? "your-model-id" : "vendor/model-id"}
                    autoComplete="off"
                    spellCheck={false}
                  />
                  {form.provider !== "CUSTOM" && (
                    <button
                      type="button"
                      className="btn-ghost shrink-0 px-3 py-2"
                      onClick={() => {
                        setCustomModel(false);
                        patch({ model: providerInfo.models[0] ?? "" });
                      }}
                    >
                      Presets
                    </button>
                  )}
                </div>
              ) : (
                <select
                  id="aiModel"
                  value={providerInfo.models.includes(form.model) ? form.model : ""}
                  onChange={(e) => {
                    if (e.target.value === CUSTOM_MODEL) {
                      setCustomModel(true);
                      patch({ model: "" });
                    } else {
                      patch({ model: e.target.value });
                    }
                  }}
                  className="input min-w-0 font-mono text-[13px]"
                >
                  <option value="">Platform default</option>
                  {providerInfo.models.map((m) => (
                    <option key={m} value={m}>
                      {m}
                    </option>
                  ))}
                  <option value={CUSTOM_MODEL}>Custom model…</option>
                </select>
              )}
            </Field>
          </div>
          {form.model.trim() && (
            <p className="min-w-0 break-all font-mono text-xs text-faint">
              Model: {form.model.trim()}
            </p>
          )}

          {form.provider === "CUSTOM" && (
            <Field
              label="Base URL"
              htmlFor="aiBaseUrl"
              hint="OpenAI-compatible base URL, https only (http://localhost allowed for local testing)."
            >
              <input
                id="aiBaseUrl"
                type="url"
                inputMode="url"
                value={form.baseUrl}
                onChange={(e) => patch({ baseUrl: e.target.value })}
                className="input min-w-0 break-all font-mono text-[13px]"
                maxLength={500}
                placeholder="https://api.example.com/v1"
                autoComplete="off"
                spellCheck={false}
              />
            </Field>
          )}

          <div className="min-w-0 rounded-lg border border-line p-4">
            <p className="label flex items-center gap-2">
              <KeyRound size={15} aria-hidden className="shrink-0 text-accent" /> Your API key (BYOK)
            </p>
            <p className="min-w-0 break-words text-sm leading-relaxed text-muted" role="status">
              {removeKey
                ? "Your stored key will be removed when you save. Undo below to keep it."
                : hasStoredKey
                  ? `A key is configured${masked ? ` (${masked})` : ""} and powers the assistant. It is never shown again — paste a new one only to replace it.`
                  : usage?.configured || platformConfigured
                    ? "A platform AI key is configured, so the assistant works without your own key. Add one to run it on your own quota instead."
                    : "No key configured. Paste your provider key; it is stored encrypted, never shown again, and never kept in this browser."}
            </p>
            <div className="mt-3 flex min-w-0 flex-wrap items-end gap-3">
              <div className="min-w-0 flex-1 basis-64">
                <Field label={hasStoredKey ? "Replace API key" : "API key"} htmlFor="byokKey">
                  <div className="flex min-w-0 gap-2">
                    <input
                      id="byokKey"
                      type={showKey ? "text" : "password"}
                      autoComplete="off"
                      autoCapitalize="off"
                      spellCheck={false}
                      value={apiKey}
                      onChange={(e) => {
                        setApiKey(e.target.value);
                        if (e.target.value.trim()) setRemoveKey(false);
                        setTestResult(null);
                      }}
                      className="input min-w-0 flex-1 font-mono text-[13px]"
                      placeholder={hasStoredKey ? "•••••••• (configured — paste to replace)" : "Paste your provider API key"}
                    />
                    <button
                      type="button"
                      className="btn-ghost shrink-0 px-3 py-2"
                      aria-label={showKey ? "Hide API key" : "Show API key"}
                      aria-pressed={showKey}
                      onClick={() => setShowKey((v) => !v)}
                    >
                      {showKey ? <EyeOff size={15} aria-hidden /> : <Eye size={15} aria-hidden />}
                    </button>
                  </div>
                </Field>
              </div>
              {hasStoredKey &&
                (removeKey ? (
                  <button type="button" className="btn-ghost shrink-0" onClick={() => setRemoveKey(false)}>
                    Undo removal
                  </button>
                ) : (
                  <button
                    type="button"
                    className="btn-ghost shrink-0 text-danger hover:border-danger/50"
                    onClick={() => {
                      setRemoveKey(true);
                      setApiKey("");
                      setTestResult(null);
                    }}
                  >
                    <Trash2 size={15} aria-hidden /> Remove key
                  </button>
                ))}
            </div>
            <div className="mt-4 flex min-w-0 flex-wrap items-center gap-3">
              <button
                type="button"
                className="btn-ghost shrink-0"
                disabled={testing || saving}
                onClick={() => void onTest()}
              >
                <PlugZap size={15} aria-hidden />
                {testing ? "Testing connection…" : "Test connection"}
              </button>
              <span className="min-w-0 break-words text-xs text-faint">
                Tests the provider, model{form.provider === "CUSTOM" ? ", base URL" : ""} and{" "}
                {typedKey ? "the key you just typed" : "your stored key"} — nothing is saved yet.
              </span>
            </div>
            {testResult && (
              <p
                role={testResult.ok ? "status" : "alert"}
                className={`mt-3 flex min-w-0 items-start gap-2 break-words rounded-lg border px-3.5 py-3 text-sm leading-relaxed ${
                  testResult.ok
                    ? "border-success/40 bg-success/10 text-success"
                    : "border-danger/40 bg-danger/10 text-danger"
                }`}
              >
                {testResult.ok ? (
                  <CheckCircle2 size={16} aria-hidden className="mt-0.5 shrink-0" />
                ) : (
                  <XCircle size={16} aria-hidden className="mt-0.5 shrink-0" />
                )}
                <span className="min-w-0 [overflow-wrap:anywhere]">{testResult.message}</span>
              </p>
            )}
          </div>

          <Field
            label="System prompt"
            htmlFor="systemPrompt"
            hint="Instructions for the assistant's tone and scope. It still answers only from your published page."
          >
            <textarea
              id="systemPrompt"
              rows={5}
              maxLength={4000}
              value={form.systemPrompt}
              onChange={(e) => patch({ systemPrompt: e.target.value })}
              className="input min-w-0 resize-y break-words"
              placeholder="You are the assistant for my portfolio. Answer briefly and only from the published content…"
            />
          </Field>

          <div className="grid min-w-0 gap-4 sm:grid-cols-2">
            <Field label="Temperature" htmlFor="temperature" hint="0 = precise, 2 = creative.">
              <input
                id="temperature"
                type="number"
                min={0}
                max={2}
                step={0.1}
                value={form.temperature ?? ""}
                onChange={(e) =>
                  patch({ temperature: e.target.value === "" ? null : Number(e.target.value) })
                }
                className="input min-w-0"
              />
            </Field>
            <Field label="Max tokens" htmlFor="maxTokens" hint="Longest answer the assistant may give.">
              <input
                id="maxTokens"
                type="number"
                min={1}
                step={1}
                value={form.maxTokens ?? ""}
                onChange={(e) =>
                  patch({ maxTokens: e.target.value === "" ? null : Number(e.target.value) })
                }
                className="input min-w-0"
              />
            </Field>
          </div>

          <button type="submit" className="btn-primary max-w-full" disabled={saving || testing}>
            {saving ? "Saving…" : "Save AI Assistant Config"}
          </button>
        </form>
      )}
    </div>
  );
}
