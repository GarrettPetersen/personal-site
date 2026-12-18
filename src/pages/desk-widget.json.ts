import data from "../data/desk.json";
import { dailyTasks, formatEffort } from "../lib/tasks.mjs";

// Phone-sized labels for titles that otherwise wrap across several lines.
const labels: Record<string, string> = {
  "Check official Steam Winter Sale entry": "Check Steam Winter Sale entry",
  "Prepare the voiced M&R trailer": "Prepare the voiced trailer",
  "Build the first playable Bombshells 1942 scenario": "Build a playable scenario",
  "Studio banking setup complete": "Studio banking",
  "Steam short description updated": "Steam description",
  "First corporate filing submitted": "First filing",
  "Steam publisher transition request submitted": "Publisher request",
  "Kindle catalogue settings checked": "Kindle settings",
};

export function GET() {
  const projects = new Map([...data.projects, ...data.archive].map(p => [p.id, p.name]));
  const picks: Array<(typeof data.tasks)[number] & { effortMinutes: { min: number; max: number }; tone: string }> = dailyTasks(data.tasks, data.dailyPlan);
  const tasks = picks.map(task => ({
    title: task.title,
    label: labels[task.title] ?? task.title,
    project: task.projectId === null ? "Portfolio" : projects.get(task.projectId),
    effort: formatEffort(task.effortMinutes),
    tone: task.tone,
  }));
  const finished = data.tasks
    .filter(task => task.status === "done" && task.completedOn)
    .sort((a, b) => b.completedOn!.localeCompare(a.completedOn!) || b.checkedAt.localeCompare(a.checkedAt))
    .map(task => ({
      date: task.completedOn,
      label: labels[task.title] ?? task.title,
    }));
  return Response.json({ date: data.dailyPlan.date, tasks, finished });
}
