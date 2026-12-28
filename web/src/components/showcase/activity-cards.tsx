import { Code2, Github, Trophy } from "lucide-react";
import type { PublicActivity } from "@/lib/activity";

/** Phase 23 stat cards + heatmap + recent feed. Absent provider = hidden. */
function num(v?: number | null): string {
  return typeof v === "number" && Number.isFinite(v) ? v.toLocaleString("en-IN") : "—";
}
function safe(url?: string): string | null {
  return url && /^https?:\/\//i.test(url) ? url : null;
}
function Card({ icon, title, username, url, rows }: {
  icon: React.ReactNode; title: string; username?: string; url?: string | null;
  rows: [string, string][];
}) {
  const href = safe(url ?? undefined);
  return (
    <div className="min-w-0 rounded-2xl border border-line bg-surface p-5 shadow-card transition hover:-translate-y-0.5">
      <div className="flex items-center justify-between gap-2">
        <h3 className="flex items-center gap-2 text-sm font-semibold text-ink">{icon}{title}</h3>
        {username && (href ? (
          <a href={href} target="_blank" rel="noopener noreferrer" className="max-w-32 truncate font-mono text-[11px] text-accent hover:underline">@{username} ↗</a>
        ) : <span className="max-w-32 truncate font-mono text-[11px] text-muted">@{username}</span>)}
      </div>
      <dl className="mt-4 grid grid-cols-3 gap-3">
        {rows.map(([label, value]) => (
          <div key={label} className="min-w-0">
            <dd className="truncate font-mono text-xl font-semibold text-ink">{value}</dd>
            <dt className="mt-0.5 text-[10px] uppercase tracking-wider text-muted">{label}</dt>
          </div>
        ))}
      </dl>
    </div>
  );
}

type Day = { date: string; count: number; level?: number };
const LEVEL_BG = ["bg-raised", "bg-success/25", "bg-success/45", "bg-success/70", "bg-success"];
function Heatmap({ days, weeks, total, label, source }: {
  days: Day[]; weeks?: Day[][]; total?: number | null;
  label?: string | null; source?: string | null;
}) {
  const max = Math.max(1, ...days.map((d) => d.count || 0));
  const bg = (d: Day) => typeof d.level === "number"
    ? LEVEL_BG[Math.min(4, Math.max(0, d.level))]
    : LEVEL_BG[d.count === 0 ? 0 : d.count / max < 0.25 ? 1 : d.count / max < 0.5 ? 2 : d.count / max < 0.75 ? 3 : 4];
  const cell = (d: Day) => (
    <span key={d.date} title={`${d.date}: ${d.count} ${label ?? "activity"}`}
      className={`h-2.5 w-2.5 rounded-[2px] ${bg(d)}`} />
  );
  const heading = typeof total === "number" && label === "contributions"
    ? `${total.toLocaleString("en-IN")} contributions in the last year`
    : label === "public activity" ? "GitHub public activity (last 90 days)"
    : "GitHub activity";
  return (
    <div className="mt-4 rounded-2xl border border-line bg-surface p-5 shadow-card">
      <h3 className="text-sm font-semibold text-ink">{heading}</h3>
      <div className="mt-3 overflow-x-auto pb-1">
        {weeks && weeks.length > 0 ? (
          <div className="flex w-max gap-1" role="img" aria-label={`${heading}, ${days.length} days`}>
            {weeks.map((week, i) => (
              <div key={i} className="grid grid-rows-7 gap-1">{week.map(cell)}</div>
            ))}
          </div>
        ) : (
          <div className="grid w-max grid-flow-col grid-rows-7 gap-1" role="img" aria-label={`${heading}, ${days.length} days`}>
            {days.map(cell)}
          </div>
        )}
      </div>
      {source && (
        <p className="mt-1 text-[11px] text-faint">
          Source: {source === "github-graphql" ? "GitHub GraphQL API"
            : source === "github-public-events" ? "GitHub public events"
            : source}
        </p>
      )}
      <p className="mt-2 flex items-center gap-1.5 text-[11px] text-faint">
        Less <span className="h-2.5 w-2.5 rounded-[2px] bg-raised" /><span className="h-2.5 w-2.5 rounded-[2px] bg-success/25" /><span className="h-2.5 w-2.5 rounded-[2px] bg-success/70" /><span className="h-2.5 w-2.5 rounded-[2px] bg-success" /> More
      </p>
    </div>
  );
}

export function ActivityCards({ activity }: { activity: PublicActivity | null }) {
  if (!activity) return null;
  const { github: gh, leetcode: lc, gfg } = activity.providers ?? {};
  if (!gh && !lc && !gfg) return null;
  const recent = (gh?.recent ?? []).slice(0, 6);
  return (
    <div className="mt-4">
      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
        {gh && <Card icon={<Github size={16} aria-hidden />} title="GitHub" username={gh.username} url={gh.profileUrl}
          rows={[["Repositories", num(gh.publicRepos)], ["Stars", num(gh.totalStars)],
            typeof gh.totalContributions === "number"
              ? ["Contributions", num(gh.totalContributions)]
              : ["Followers", num(gh.followers)]]} />}
        {lc && <Card icon={<Code2 size={16} aria-hidden />} title="LeetCode" username={lc.username} url={lc.profileUrl}
          rows={[["Solved", num(lc.solvedTotal ?? lc.totalSolved)], ["Easy · Med · Hard", `${num(lc.easySolved)}·${num(lc.mediumSolved)}·${num(lc.hardSolved)}`], ["Ranking", num(lc.ranking)]]} />}
        {gfg && <Card icon={<Trophy size={16} aria-hidden />} title="GeeksforGeeks" username={gfg.username} url={gfg.profileUrl}
          rows={[["Score", num(gfg.codingScore ?? gfg.score)], ["Problems", num(gfg.totalProblemsSolved ?? gfg.problemsSolved)], ["Institute rank", num(gfg.instituteRank)]]} />}
      </div>
      {gh?.heatmap && gh.heatmap.length > 0 && (
        <Heatmap days={gh.heatmap} weeks={gh.heatmapWeeks}
          total={gh.totalContributions} label={gh.heatmapLabel} source={gh.heatmapSource} />
      )}
      {recent.length > 0 && (
        <div className="mt-4 rounded-2xl border border-line bg-surface p-5 shadow-card">
          <h3 className="text-sm font-semibold text-ink">Recent activity</h3>
          <ul className="mt-3 space-y-2 text-sm text-muted">
            {recent.map((e, i) => (
              <li key={i} className="flex min-w-0 flex-wrap gap-x-2">
                <span className="font-medium text-ink">{(e.type ?? "Activity").replace(/Event$/, "")}</span>
                {e.repo && <span className="min-w-0 break-all font-mono text-xs">{e.repo}</span>}
                {e.createdAt && <time className="text-xs text-faint">{new Date(e.createdAt).toLocaleDateString("en-IN", { day: "numeric", month: "short", year: "numeric" })}</time>}
              </li>
            ))}
          </ul>
        </div>
      )}
    </div>
  );
}
