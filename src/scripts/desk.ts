import { daysBetween, formatDate, isRecentCompletion, isStale, localDate, monthCells } from "../lib/desk.mjs";
import { requiredElement } from "../lib/dom";

const calendar = requiredElement("[data-calendar]", HTMLElement);
const grid = requiredElement("[data-calendar-grid]", HTMLElement);
const monthLabel = requiredElement("[data-month-label]", HTMLElement);
const agenda = requiredElement("[data-agenda]", HTMLElement);
const emptyAgenda = requiredElement("[data-agenda-empty]", HTMLElement);
const reset = requiredElement("[data-calendar-reset]", HTMLButtonElement);
const eventData = requiredElement("#desk-calendar-data", HTMLElement).dataset.events;
if (!eventData) throw new Error("Missing calendar events");
type CalendarEvent = { date: string; title: string; kind: string; note: string };
const events: CalendarEvent[] = JSON.parse(eventData);
let year = Number(calendar.dataset.year), month = Number(calendar.dataset.month);
if (!Number.isInteger(year) || !Number.isInteger(month)) throw new Error("Invalid calendar month");

function renderAgenda(date?: string) {
  let visible = 0;
  for (const event of agenda.querySelectorAll<HTMLElement>("[data-event-date]")) {
    if (!event.dataset.eventDate) throw new Error("Calendar event has no date");
    event.hidden = date ? event.dataset.eventDate !== date : event.dataset.eventDate < localDate();
    if (!event.hidden) visible++;
  }
  emptyAgenda.hidden = visible > 0;
  emptyAgenda.textContent = date ? `No events on ${formatDate(date)}.` : "No upcoming dates recorded.";
  reset.hidden = !date;
}

let selectedDate: string | undefined;
function renderMonth() {
  const today = localDate();
  monthLabel.textContent = new Intl.DateTimeFormat("en-CA", { timeZone: "UTC", month: "long", year: "numeric" }).format(new Date(Date.UTC(year, month, 1, 12)));
  grid.replaceChildren();
  for (const date of monthCells(year, month)) {
    if (!date) { grid.append(document.createElement("span")); continue; }
    const matches = events.filter((event) => event.date === date);
    const day = document.createElement("button");
    day.type = "button";
    day.className = "desk-day";
    day.textContent = String(Number(date.slice(-2)));
    day.setAttribute("aria-label", `${formatDate(date, { weekday: "long", month: "long", day: "numeric", year: "numeric" })}${matches.length ? ": " + matches.map((event) => event.title).join(", ") : ": no events"}`);
    day.setAttribute("aria-pressed", String(selectedDate === date));
    if (date === today) { day.classList.add("desk-day--today"); day.setAttribute("aria-current", "date"); }
    if (matches.length) day.classList.add(matches.some((event) => event.kind === "confirmed") ? "desk-day--confirmed" : "desk-day--event");
    day.addEventListener("click", () => { selectedDate = date; renderAgenda(date); renderMonth(); grid.querySelector<HTMLButtonElement>(`[aria-pressed="true"]`)!.focus(); });
    grid.append(day);
  }
}

for (const button of document.querySelectorAll<HTMLButtonElement>("[data-month-step]")) {
  button.hidden = false;
  button.addEventListener("click", () => {
    const next = new Date(Date.UTC(year, month + Number(button.dataset.monthStep), 1, 12));
    year = next.getUTCFullYear(); month = next.getUTCMonth(); selectedDate = undefined;
    renderMonth(); renderAgenda();
  });
}
reset.addEventListener("click", () => { selectedDate = undefined; renderAgenda(); renderMonth(); });

function refreshDonePile(today: string) {
  const pile = document.querySelector<HTMLElement>("[data-finished-day]");
  const archive = pile?.querySelector<HTMLDetailsElement>("[data-finished-archive]");
  if (!pile || !archive || pile.dataset.finishedDay === today) return;

  const recent = pile.querySelector<HTMLElement>("[data-finished-recent]")!;
  const older = pile.querySelector<HTMLElement>("[data-finished-older]")!;
  const oldCount = pile.querySelector<HTMLElement>("[data-finished-older-count]")!;
  const empty = pile.querySelector<HTMLElement>("[data-finished-empty]")!;
  for (const piece of pile.querySelectorAll<HTMLDetailsElement>("[data-completion-day]")) {
    const day = piece.dataset.completionDay!;
    const group = isRecentCompletion(day, today) ? recent : older;
    if (piece.parentElement === group) continue;
    const before = Array.from(group.children).find(el => (el as HTMLElement).dataset.completionDay! < day);
    group.insertBefore(piece, before ?? null);
  }
  recent.hidden = recent.childElementCount === 0;
  empty.hidden = !recent.hidden;
  archive.hidden = older.childElementCount === 0;
  oldCount.textContent = String(older.childElementCount);
  pile.dataset.finishedDay = today;
}

function revealLinkedTask() {
  const task = document.getElementById(location.hash.slice(1));
  const shelf = task?.closest<HTMLDetailsElement>("[data-finished-archive], .desk-task-shelf");
  if (shelf && task instanceof HTMLDetailsElement) {
    shelf.open = true;
    task.open = true;
    task.scrollIntoView();
  }
}

function refreshDates() {
  refreshDonePile(localDate());
  const dailyBoard = requiredElement("[data-daily-date]", HTMLElement);
  requiredElement("[data-daily-title]", HTMLElement).textContent = dailyBoard.dataset.dailyDate === localDate() ? "Owner priorities" : "Last reviewed priorities";
  const freshness = requiredElement("[data-reviewed-at]", HTMLElement);
  const reviewedAt = freshness.dataset.reviewedAt;
  if (!reviewedAt) throw new Error("Missing review timestamp");
  const state = requiredElement("[data-check-state]", HTMLElement), stale = isStale(reviewedAt);
  state.textContent = stale ? "Review overdue" : "Reviewed";
  state.classList.toggle("check-state--stale", stale);
  for (const metric of document.querySelectorAll<HTMLElement>("[data-observed-at]")) {
    const label = metric.querySelector<HTMLElement>("[data-metric-stale]");
    if (!metric.dataset.observedAt || !label) throw new Error("Missing metric freshness data");
    label.hidden = !isStale(metric.dataset.observedAt);
  }
  const launch = requiredElement("[data-launch-date]", HTMLElement);
  if (!launch.dataset.launchDate) throw new Error("Missing launch date");
  const days = daysBetween(localDate(), launch.dataset.launchDate), count = requiredElement("[data-launch-count]", HTMLElement), label = document.createElement("span");
  count.replaceChildren(document.createTextNode(days > 0 ? String(days) : days === 0 ? "Today" : "Past date"));
  label.textContent = days > 0 ? "days to launch" : days === 0 ? "Launch day" : "Confirm launch outcome";
  count.append(label);
}

refreshDates(); renderMonth(); renderAgenda(); revealLinkedTask();
window.addEventListener("hashchange", revealLinkedTask);
document.addEventListener("visibilitychange", () => { if (!document.hidden) { refreshDates(); renderMonth(); renderAgenda(selectedDate); } });

function setupSteamSales() {
  const sales = requiredElement("#steam-sales", HTMLElement);
  const readout = sales.querySelector('output')!;
  const tabs = sales.querySelectorAll<HTMLButtonElement>('.controls button');
  const charts = sales.querySelectorAll<HTMLElement>('.window');
  charts.forEach((chart, index) => {
    const bars = chart.querySelectorAll('button');
    function select(bar: HTMLButtonElement) {
      sales.querySelector('.selected')?.classList.remove('selected');
      bar.classList.add('selected');
      readout.textContent = bar.getAttribute('aria-label');
    }
    for (const bar of bars) {
      for (const event of ['pointerenter','focus','click']) bar.addEventListener(event, () => select(bar));
    }
    tabs[index]!.addEventListener('click', () => {
      charts.forEach((panel,i) => panel.hidden = i !== index);
      tabs.forEach((tab,i) => tab.setAttribute('aria-pressed', String(i === index)));
      select(bars[bars.length-1]!);
    });
    if (!index) select(bars[bars.length-1]!);
  });
}

setupSteamSales();
