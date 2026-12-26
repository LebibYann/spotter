const WEEKDAYS = ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'] as const;
const MONTHS = [
  'Jan',
  'Feb',
  'Mar',
  'Apr',
  'May',
  'Jun',
  'Jul',
  'Aug',
  'Sep',
  'Oct',
  'Nov',
  'Dec',
] as const;

/** A day as the API writes it, `yyyy-MM-dd`, or an instant. */
export type DateInput = string | Date;

const CALENDAR_DAY = /^(\d{4})-(\d{2})-(\d{2})$/;

/**
 * A calendar day has no zone: `2026-12-17` is the 17th wherever the browser is, so it is read as a local
 * date and never shifted. An instant is read as the browser's local time.
 */
function toDate(value: DateInput): Date {
  if (value instanceof Date) return value;
  const day = CALENDAR_DAY.exec(value);
  return day ? new Date(Number(day[1]), Number(day[2]) - 1, Number(day[3])) : new Date(value);
}

function startOfDay(date: Date): number {
  return new Date(date.getFullYear(), date.getMonth(), date.getDate()).getTime();
}

/** The three-letter weekday of a calendar day: "Thu". */
export function formatWeekday(value: DateInput): string {
  return WEEKDAYS[toDate(value).getDay()];
}

/**
 * The one way the app writes a day: "Thu 17 Dec" in the current year, "17 Dec 2025" in any other,
 * where the weekday no longer helps.
 */
export function formatDay(value: DateInput, now: Date = new Date()): string {
  const date = toDate(value);
  const month = MONTHS[date.getMonth()];
  if (date.getFullYear() === now.getFullYear()) {
    return `${WEEKDAYS[date.getDay()]} ${date.getDate()} ${month}`;
  }
  return `${date.getDate()} ${month} ${date.getFullYear()}`;
}

function clock(date: Date): string {
  return `${String(date.getHours()).padStart(2, '0')}:${String(date.getMinutes()).padStart(2, '0')}`;
}

function partOfDay(date: Date): 'morning' | 'afternoon' | 'evening' {
  if (date.getHours() < 12) return 'morning';
  return date.getHours() < 18 ? 'afternoon' : 'evening';
}

/**
 * When something happened or ends. Today and yesterday read as words ("yesterday evening"). Any other
 * moment, in the past or the future, is a day and a time ("Thu 17 Dec, 14:22").
 */
export function formatMoment(value: DateInput, now: Date = new Date()): string {
  const date = toDate(value);
  const daysAgo = Math.round((startOfDay(now) - startOfDay(date)) / 86_400_000);
  const part = partOfDay(date);
  if (daysAgo === 0 && date.getTime() <= now.getTime()) return `this ${part}`;
  if (daysAgo === 1) return `yesterday ${part}`;
  return `${formatDay(date, now)}, ${clock(date)}`;
}
