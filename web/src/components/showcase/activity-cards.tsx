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

function Heatmap({ days }: { days: { date: string; count: number }[] }) {
  const max = Math.max(1, ...days.map((d) => d.count || 0));
  const level = (c: number) => c === 0 ? "bg-raised" : c / max < 0.25 ? "bg-success/25" : c / max < 0.5 ? "bg-success/45" : c / max < 0.75 ? "bg-success/70" : "bg-success";
  return (
    <div className="mt-4 rounded-2xl border border-line bg-surface p-5 shadow-card">
      <h3 className="text-sm font-semibold text-ink">GitHub activity</h3>
      <div className="mt-3 overflow-x-auto pb-1">
        <div className="grid w-max grid-flow-col grid-rows-7 gap-1" role="img" aria-label={`GitHub activity over ${days.length} days`}>
          {days.map((d) => (
            <span key={d.date} title={`${d.date}: ${d.count}`} className={`h-2.5 w-2.5 rounded-[2px] ${level(d.count || 0)}`} />
          ))}
        </div>
      </div>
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
          rows={[["Repositories", num(gh.publicRepos)], ["Stars", num(gh.totalStars)], ["Followers", num(gh.followers)]]} />}
        {lc && <Card icon={<Code2 size={16} aria-hidden />} title="LeetCode" username={lc.username} url={lc.profileUrl}
          rows={[["Solved", num(lc.totalSolved)], ["Easy · Med · Hard", `${num(lc.easySolved)}·${num(lc.mediumSolved)}·${num(lc.hardSolved)}`], ["Ranking", num(lc.ranking)]]} />}
        {gfg && <Card icon={<Trophy size={16} aria-hidden />} title="GeeksforGeeks" username={gfg.username} url={gfg.profileUrl}
          rows={[["Score", num(gfg.score)], ["Problems", num(gfg.problemsSolved)], ["Platform", "GFG"]]} />}
      </div>
      {gh?.heatmap && gh.heatmap.length > 0 && <Heatmap days={gh.heatmap} />}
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
