import type { Config } from "tailwindcss";

const config: Config = {
  darkMode: "class",
  content: ["./src/**/*.{ts,tsx}"],
  theme: {
    extend: {
      colors: {
        bg: "rgb(var(--bg) / <alpha-value>)",
        surface: "rgb(var(--surface) / <alpha-value>)",
        raised: "rgb(var(--raised) / <alpha-value>)",
        ink: "rgb(var(--ink) / <alpha-value>)",
        muted: "rgb(var(--muted) / <alpha-value>)",
        faint: "rgb(var(--faint) / <alpha-value>)",
        line: "rgb(var(--line) / <alpha-value>)",
        accent: "rgb(var(--accent) / <alpha-value>)",
        "accent-ink": "rgb(var(--accent-ink) / <alpha-value>)",
        "accent-soft": "rgb(var(--accent-soft) / <alpha-value>)",
        danger: "rgb(var(--danger) / <alpha-value>)",
        success: "rgb(var(--success) / <alpha-value>)",
        admin: { canvas: "#0a0a12", panel: "#0f0f1a", card: "#141421", raised: "#1f2430", hover: "#161924", line: "#232938", brand: "#5e5ce6" },
      },
      fontFamily: {
        // Phase 9: Lexend headings (serif key kept as legacy alias so
        // existing heading classes adopt Lexend), Inter interface,
        // Open Sans body, Roboto Mono technical data.
        heading: ["var(--font-heading)", "var(--font-sans)", "system-ui", "sans-serif"],
        serif: ["var(--font-heading)", "var(--font-sans)", "system-ui", "sans-serif"],
        sans: ["var(--font-sans)", "system-ui", "sans-serif"],
        body: ["var(--font-body)", "var(--font-sans)", "system-ui", "sans-serif"],
        mono: ["var(--font-mono)", "ui-monospace", "monospace"],
      },
      borderRadius: { DEFAULT: "8px", lg: "12px", xl: "16px", "2xl": "20px" },
      boxShadow: {
        card: "0 1px 2px rgb(2 6 23 / 0.08), 0 12px 32px -16px rgb(2 6 23 / 0.25)",
        raised: "0 2px 4px rgb(2 6 23 / 0.10), 0 20px 44px -20px rgb(2 6 23 / 0.35)",
        glow: "0 0 0 1px rgb(99 102 241 / 0.35), 0 8px 28px -10px rgb(99 102 241 / 0.55)",
        inset: "inset 0 1px 0 rgb(255 255 255 / 0.06)",
      },
      keyframes: {
        "fade-up": { from: { opacity: "0", transform: "translateY(8px)" }, to: { opacity: "1", transform: "translateY(0)" } },
      },
      animation: { "fade-up": "fade-up 0.45s ease-out both" },
    },
  },
  plugins: [],
};
export default config;
