import data from "../data/desk.json";
import { dailyTasks, formatEffort } from "../lib/tasks.mjs";

export function GET() {
  const projects = new Map([...data.projects, ...data.archive].map(p => [p.id, p.name]));
  const picks: Array<(typeof data.tasks)[number] & { effortMinutes: { min: number; max: number }; tone: string }> = dailyTasks(data.tasks, data.dailyPlan);
  const tasks = picks.map(task => ({
    title: task.title,
    project: task.projectId === null ? "Portfolio" : projects.get(task.projectId),
    effort: formatEffort(task.effortMinutes),
    tone: task.tone,
  }));
  return Response.json({ date: data.dailyPlan.date, tasks });
}
