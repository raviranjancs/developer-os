/** Human project-category label, shared by profile + resume. */
export function formatCategory(category: string): string {
  const key = category.trim().toLowerCase().replace(/[_\s]+/g, "-");
  if (key === "full-stack" || key === "fullstack") return "Full-Stack";
  if (key === "ai-ml" || key === "ai/ml" || key === "ml" || key === "ai") return "AI / ML";
  if (key === "backend" || key === "back-end") return "Backend";
  if (key === "frontend" || key === "front-end") return "Frontend";
  return category.trim().replace(/_/g, " ").replace(/\b\w/g, (c) => c.toUpperCase());
}
