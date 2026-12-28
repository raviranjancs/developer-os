# Premium UI Phase 2
One system: accent #2563EB solid both themes (dark small accent text #93c5fd for contrast), no gradients/glow (public grid/glow background removed, shadow-glow token deleted), card radius rounded-xl, buttons min-h-11 rounded-lg, inputs same, focus-visible ring.
Utilities: .page-x .section-y .h-display .h-section .h-card .body-copy .panel .chip in globals.css for landing/auth/dashboard//u//b.
Hardcoded sky/indigo/purple replaced with accent tokens; resume accent #2563EB.
Overflow: body overflow-x clip, media max-width 100%, min-width 0 guard; tables own scroll, heatmap own scroll. Width audit code-level 360/768/1024/1440/1920; live visual after deploy.
Template data-accent variants remain user-choice accents on public templates.
