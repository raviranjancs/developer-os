import type { ReactNode } from "react";
import {
  parseMarkdown,
  type MarkdownBlock,
  type MarkdownInline,
} from "@/lib/markdown";
import { safeHttpUrl } from "@/lib/safe-url";

/**
 * Phase 8A — renders the safe markdown subset (lib/markdown.ts) as
 * React nodes. User text is never injected as HTML: raw HTML in the
 * source shows as literal text and only http(s) links/images (via
 * safeHttpUrl) become elements. Shared by the Writing Studio preview,
 * the public article page, and public writing cards so preview and
 * published rendering cannot drift.
 */

function renderInline(nodes: MarkdownInline[], keyPrefix: string): ReactNode[] {
  return nodes.map((node, i) => {
    const key = `${keyPrefix}-${i}`;
    switch (node.type) {
      case "text":
        return <span key={key}>{node.text}</span>;
      case "break":
        return <br key={key} />;
      case "bold":
        return <strong key={key}>{renderInline(node.children, key)}</strong>;
      case "italic":
        return <em key={key}>{renderInline(node.children, key)}</em>;
      case "code":
        return (
          <code
            key={key}
            className="rounded bg-neutral-500/15 px-1 py-0.5 font-mono text-[0.9em]"
          >
            {node.text}
          </code>
        );
      case "link":
        return (
          <a
            key={key}
            href={node.href}
            target="_blank"
            rel="noopener noreferrer"
            className="font-medium text-accent underline decoration-accent/40 underline-offset-2 hover:decoration-accent"
          >
            {renderInline(node.children, key)}
          </a>
        );
      case "image":
        return (
          // eslint-disable-next-line @next/next/no-img-element
          <img
            key={key}
            src={node.src}
            alt={node.alt}
            loading="lazy"
            decoding="async"
            className="my-2 max-w-full rounded-lg border border-line"
          />
        );
    }
  });
}

const HEADING_CLASSES: Record<number, string> = {
  1: "mt-8 text-2xl font-bold tracking-tight first:mt-0",
  2: "mt-7 text-xl font-bold tracking-tight first:mt-0",
  3: "mt-6 text-lg font-semibold first:mt-0",
  4: "mt-5 text-base font-semibold first:mt-0",
};

function renderBlock(block: MarkdownBlock, key: string): ReactNode {
  switch (block.type) {
    case "heading": {
      const Tag = `h${block.level + 1}` as "h2" | "h3" | "h4" | "h5";
      return (
        <Tag key={key} className={HEADING_CLASSES[block.level]}>
          {renderInline(block.children, key)}
        </Tag>
      );
    }
    case "paragraph":
      return (
        <p key={key} className="mt-4 leading-relaxed first:mt-0">
          {renderInline(block.children, key)}
        </p>
      );
    case "list": {
      const Tag = block.ordered ? "ol" : "ul";
      return (
        <Tag
          key={key}
          className={`mt-4 space-y-1.5 pl-6 leading-relaxed first:mt-0 ${
            block.ordered ? "list-decimal" : "list-disc"
          }`}
        >
          {block.items.map((item, i) => (
            <li key={`${key}-${i}`}>{renderInline(item, `${key}-${i}`)}</li>
          ))}
        </Tag>
      );
    }
    case "quote":
      return (
        <blockquote
          key={key}
          className="mt-4 border-l-4 border-accent/40 pl-4 italic text-muted first:mt-0"
        >
          {renderInline(block.children, key)}
        </blockquote>
      );
    case "code":
      return (
        <pre
          key={key}
          className="mt-4 overflow-x-auto rounded-lg bg-neutral-900 p-4 font-mono text-[13px] leading-relaxed text-neutral-100 first:mt-0"
        >
          <code>{block.text}</code>
        </pre>
      );
    case "rule":
      return <hr key={key} className="my-8 border-line" />;
  }
}

export function Markdown({
  text,
  className,
}: {
  text: string | null | undefined;
  className?: string;
}) {
  const blocks = parseMarkdown(text, safeHttpUrl);
  if (blocks.length === 0) return null;
  return (
    <div className={className}>
      {blocks.map((block, i) => renderBlock(block, `md-${i}`))}
    </div>
  );
}
