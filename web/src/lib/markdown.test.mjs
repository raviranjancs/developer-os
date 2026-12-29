// Phase 8A safe-markdown parser + XSS inertness. Run: npm test
// (Node >= 22 strips TS types, same as the other src/lib/*.test.mjs.)
import assert from "node:assert/strict";
import { parseMarkdown, readingStats } from "./markdown.ts";
import { safeHttpUrl } from "./safe-url.ts";

const parse = (src) => parseMarkdown(src, safeHttpUrl);
const types = (blocks) => blocks.map((b) => b.type);

// Headings, paragraph with bold/italic/code, lists, quote, rule, fence.
const doc = parse(
  [
    "# Title",
    "",
    "Hello **bold** and *italic* and `code`.",
    "",
    "- one",
    "- two",
    "",
    "1. first",
    "2. second",
    "",
    "> quoted",
    "",
    "---",
    "",
    "```ts",
    "const x = 1 < 2;",
    "```",
  ].join("\n"),
);
assert.deepEqual(types(doc), [
  "heading", "paragraph", "list", "list", "quote", "rule", "code",
]);
assert.equal(doc[0].level, 1);
assert.deepEqual(
  doc[1].children.map((n) => n.type),
  ["text", "bold", "text", "italic", "text", "code", "text"],
);
assert.equal(doc[2].ordered, false);
assert.equal(doc[2].items.length, 2);
assert.equal(doc[3].ordered, true);
assert.equal(doc[6].language, "ts");
assert.equal(doc[6].text, "const x = 1 < 2;");

// Raw HTML stays literal text — never a node type the renderer emits.
const html = parse('<script>alert(1)</script> and <img src=x onerror=alert(1)>');
assert.deepEqual(types(html), ["paragraph"]);
assert.ok(html[0].children.every((n) => n.type === "text"));
assert.ok(html[0].children[0].text.includes("<script>"));

// Dangerous link/image targets are not links/images; https ones are.
const links = parse(
  "[ok](https://example.com) [bad](javascript:alert(1)) ![pic](https://cdn.example/a.png) ![evil](data:text/html;base64,x)",
);
const kinds = links[0].children.map((n) => n.type);
assert.deepEqual(kinds, ["link", "text", "text", "text", "image", "text", "text"]);
assert.equal(links[0].children[0].href, "https://example.com/");

// Markup inside code spans/fences is literal.
const codeSpan = parse("`**not bold**`");
assert.deepEqual(codeSpan[0].children, [{ type: "code", text: "**not bold**" }]);

// Unclosed fence / bold do not crash and lose nothing.
assert.deepEqual(types(parse("```\nnever closed")), ["code"]);
assert.equal(parse("```\nnever closed")[0].text, "never closed");
assert.deepEqual(parse("**unclosed")[0].children, [
  { type: "text", text: "**unclosed" },
]);

// Legacy plain text: paragraphs + single-newline breaks preserved.
const legacy = parse("line one\nline two\n\nnext para");
assert.deepEqual(types(legacy), ["paragraph", "paragraph"]);
assert.deepEqual(
  legacy[0].children.map((n) => n.type),
  ["text", "break", "text"],
);

// Empty input.
assert.deepEqual(parse(""), []);
assert.deepEqual(parse(null), []);
assert.deepEqual(parse("   \n\n "), []);

// Reading stats.
assert.deepEqual(readingStats(""), { words: 0, minutes: 0 });
assert.deepEqual(readingStats("one two three"), { words: 3, minutes: 1 });
assert.equal(readingStats("word ".repeat(401)).minutes, 3);
