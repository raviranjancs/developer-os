/**
 * Phase 8A — safe markdown subset parser (Writing Studio).
 *
 * Pure text -> AST-lite. There is deliberately NO HTML handling: raw
 * HTML in the source is just text, and the React renderer
 * (components/markdown.tsx) turns nodes into elements — never
 * dangerouslySetInnerHTML. Links/images only become link/image nodes
 * when the caller's URL sanitizer (lib/safe-url safeHttpUrl) accepts
 * the target; otherwise the literal source renders as plain text, so
 * `[x](javascript:alert(1))` is inert.
 *
 * Supported: #–#### headings, paragraphs, **bold**, *italic* /
 * _italic_, `code`, fenced code blocks, [text](url), ![alt](url),
 * - / * bullet lists, 1. numbered lists, > blockquotes, --- rules.
 * Tables and raw HTML are intentionally not supported (render as
 * text). Plain-text legacy articles render unchanged: blank-line
 * separated paragraphs, single newlines preserved as line breaks.
 */

export type MarkdownInline =
  | { type: "text"; text: string }
  | { type: "bold"; children: MarkdownInline[] }
  | { type: "italic"; children: MarkdownInline[] }
  | { type: "code"; text: string }
  | { type: "link"; href: string; children: MarkdownInline[] }
  | { type: "image"; src: string; alt: string }
  | { type: "break" };

export type MarkdownBlock =
  | { type: "heading"; level: 1 | 2 | 3 | 4; children: MarkdownInline[] }
  | { type: "paragraph"; children: MarkdownInline[] }
  | { type: "list"; ordered: boolean; items: MarkdownInline[][] }
  | { type: "quote"; children: MarkdownInline[] }
  | { type: "code"; text: string; language: string | null }
  | { type: "rule" };

export type UrlSanitizer = (url: string) => string | null;

/* ---------------------------------------------------------------- inline */

// One pass over the line; earliest match wins, code spans first so
// markup inside backticks stays literal.
const INLINE_PATTERN =
  "(`[^`\\n]+`)|(!\\[[^\\]\\n]*\\]\\([^)\\s]+\\))|(\\[[^\\]\\n]+\\]\\([^)\\s]+\\))|(\\*\\*[^*\\n]+\\*\\*)|(__[^_\\n]+__)|(\\*[^*\\n]+\\*)|(_[^_\\n]+_)";

export function parseInline(text: string, sanitize: UrlSanitizer): MarkdownInline[] {
  const nodes: MarkdownInline[] = [];
  let last = 0;
  // Fresh regex per call: parseInline recurses for bold/link labels,
  // and a shared /g regex's lastIndex would corrupt the outer scan.
  const inlineRe = new RegExp(INLINE_PATTERN, "g");
  let match: RegExpExecArray | null;
  while ((match = inlineRe.exec(text)) !== null) {
    if (match.index > last) {
      nodes.push({ type: "text", text: text.slice(last, match.index) });
    }
    const token = match[0];
    if (match[1]) {
      nodes.push({ type: "code", text: token.slice(1, -1) });
    } else if (match[2] || match[3]) {
      const isImage = Boolean(match[2]);
      const inner = /!?\[([^\]]*)\]\(([^)\s]+)\)/.exec(token);
      const label = inner?.[1] ?? "";
      const href = inner ? sanitize(inner[2]) : null;
      if (href && isImage) {
        nodes.push({ type: "image", src: href, alt: label });
      } else if (href) {
        nodes.push({ type: "link", href, children: parseInline(label, sanitize) });
      } else {
        // Unsafe/absent URL: keep the literal source as text.
        nodes.push({ type: "text", text: token });
      }
    } else if (match[4] || match[5]) {
      nodes.push({ type: "bold", children: parseInline(token.slice(2, -2), sanitize) });
    } else {
      nodes.push({ type: "italic", children: parseInline(token.slice(1, -1), sanitize) });
    }
    last = match.index + token.length;
  }
  if (last < text.length) nodes.push({ type: "text", text: text.slice(last) });
  return nodes;
}

/** Inline nodes for a multi-line run, single newlines as breaks. */
function inlineLines(lines: string[], sanitize: UrlSanitizer): MarkdownInline[] {
  const nodes: MarkdownInline[] = [];
  lines.forEach((line, i) => {
    if (i > 0) nodes.push({ type: "break" });
    nodes.push(...parseInline(line, sanitize));
  });
  return nodes;
}

/* ----------------------------------------------------------------- blocks */

const HEADING_RE = /^(#{1,4})\s+(.*)$/;
const RULE_RE = /^\s*(?:-{3,}|\*{3,}|_{3,})\s*$/;
const BULLET_RE = /^\s*[-*]\s+(.*)$/;
const NUMBERED_RE = /^\s*\d+[.)]\s+(.*)$/;
const QUOTE_RE = /^\s*>\s?(.*)$/;
const FENCE_RE = /^\s*```(\S*)\s*$/;

export function parseMarkdown(
  source: string | null | undefined,
  sanitize: UrlSanitizer,
): MarkdownBlock[] {
  if (!source || !source.trim()) return [];
  const lines = source.replace(/\r\n?/g, "\n").split("\n");
  const blocks: MarkdownBlock[] = [];
  let paragraph: string[] = [];

  const flushParagraph = () => {
    if (paragraph.length > 0) {
      blocks.push({ type: "paragraph", children: inlineLines(paragraph, sanitize) });
      paragraph = [];
    }
  };

  for (let i = 0; i < lines.length; i++) {
    const line = lines[i];

    const fence = FENCE_RE.exec(line);
    if (fence) {
      flushParagraph();
      const code: string[] = [];
      i++;
      while (i < lines.length && !FENCE_RE.test(lines[i])) {
        code.push(lines[i]);
        i++;
      }
      // Unclosed fence: everything to EOF is code (no crash, no loss).
      blocks.push({ type: "code", text: code.join("\n"), language: fence[1] || null });
      continue;
    }

    if (!line.trim()) {
      flushParagraph();
      continue;
    }

    const heading = HEADING_RE.exec(line);
    if (heading) {
      flushParagraph();
      blocks.push({
        type: "heading",
        level: heading[1].length as 1 | 2 | 3 | 4,
        children: parseInline(heading[2].trim(), sanitize),
      });
      continue;
    }

    if (RULE_RE.test(line)) {
      flushParagraph();
      blocks.push({ type: "rule" });
      continue;
    }

    if (QUOTE_RE.test(line)) {
      flushParagraph();
      const quoted: string[] = [];
      while (i < lines.length && QUOTE_RE.test(lines[i])) {
        quoted.push(QUOTE_RE.exec(lines[i])?.[1] ?? "");
        i++;
      }
      i--; // outer loop advances past the last quoted line
      blocks.push({ type: "quote", children: inlineLines(quoted, sanitize) });
      continue;
    }

    const bullet = BULLET_RE.exec(line);
    const numbered = bullet ? null : NUMBERED_RE.exec(line);
    if (bullet || numbered) {
      flushParagraph();
      const ordered = Boolean(numbered);
      const items: MarkdownInline[][] = [];
      const itemRe = ordered ? NUMBERED_RE : BULLET_RE;
      while (i < lines.length) {
        const item = itemRe.exec(lines[i]);
        if (!item) break;
        items.push(parseInline(item[1].trim(), sanitize));
        i++;
      }
      i--;
      blocks.push({ type: "list", ordered, items });
      continue;
    }

    paragraph.push(line);
  }
  flushParagraph();
  return blocks;
}

/** Word count + reading time for the editor (200 wpm, min 1 when non-empty). */
export function readingStats(text: string | null | undefined): {
  words: number;
  minutes: number;
} {
  const words = (text ?? "").trim().split(/\s+/).filter(Boolean).length;
  return { words, minutes: words === 0 ? 0 : Math.max(1, Math.ceil(words / 200)) };
}
