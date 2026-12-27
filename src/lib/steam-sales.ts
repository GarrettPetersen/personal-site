import report from '../data/steam-sales.json';
import { parseDate } from './dates.mjs';

export const { days, asOf } = report;
export const start = days[0]!.date;
export const end = days.at(-1)!.date;

// All amounts use Steam's 1/10,000 USD units until display.
export const totals = { gross: 0, returns: 0, tax: 0, store: 0 };
let subsequentStore = 0;
let expected = parseDate('2026-11-18').getTime();
for (const day of days) {
  if (parseDate(day.date).getTime() !== expected || day.gross - day.returns + day.tax !== day.store)
    throw new Error('Invalid Steam sales series');
  expected += 86400000;
  for (const field of Object.keys(totals) as (keyof typeof totals)[]) {
    totals[field] += day[field];
    if (!Number.isSafeInteger(day[field]) || !Number.isSafeInteger(totals[field]))
      throw new Error('Missing or invalid Steam amount');
  }
  if (day.date >= '2026-12-01') subsequentStore += day.store;
}
if (end < '2026-11-30') throw new Error('Missing November statement period');

// November statement, base-game package only. Excludes the separate Direct fee credit.
export const novemberShareCents = 2057319;
export const developerPercent = 70;
export const developerCents = novemberShareCents + Math.round(subsequentStore * developerPercent / 10000);
export const valveCents = Math.round(totals.store / 100) - developerCents;
export const steamReport = {
  amountCents: developerCents, currency: 'USD', periodStart: start, periodEnd: end,
  basis: 'estimated', observedAt: asOf, source: 'Steam Sales CSV and November revenue share statement',
};
