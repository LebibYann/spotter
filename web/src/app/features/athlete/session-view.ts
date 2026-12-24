import { ChipStatus } from '../../shared/status-chip';
import { formatDay, formatMoment } from '../../shared/dates';
import { IsoDate, LoadType, SessionExercise, Target } from './athlete-api';

/** How a session stands: still to do, done and open to correction, or done and locked (R6). */
export type SessionStatus = 'PLANNED' | 'LOGGED' | 'LOCKED';

export function statusOf(
  session: { log: { correctableUntil: string } | null },
  now: Date = new Date(),
): SessionStatus {
  if (!session.log) return 'PLANNED';
  // At exactly the end of the window the session is locked.
  return now.getTime() < Date.parse(session.log.correctableUntil) ? 'LOGGED' : 'LOCKED';
}

export const STATUS_LABELS: Record<SessionStatus, string> = {
  PLANNED: 'To do',
  LOGGED: 'Logged',
  LOCKED: 'Locked',
};

/** A locked log is still a done session. */
export const STATUS_CHIPS: Record<SessionStatus, ChipStatus> = {
  PLANNED: 'todo',
  LOGGED: 'done',
  LOCKED: 'done',
};

/** The exercise's name. The API has none once the coach has deleted the exercise. */
export function exerciseName(exercise: Pick<SessionExercise, 'name'>): string {
  return exercise.name ?? 'Deleted exercise';
}

/** The target as words. A load with no computed value says so: it never shows a number the API did not give. */
export function describeTarget(
  exercise: Pick<SessionExercise, 'target' | 'loadType' | 'loadValue'>,
): string {
  const { target } = exercise;
  switch (target.kind) {
    case 'KG':
      return exercise.loadType === 'PERCENT_OF_MAX'
        ? `${target.value} kg (${exercise.loadValue}% of max)`
        : `${target.value} kg`;
    case 'RPE':
      return `RPE ${target.value}`;
    case 'NO_MAX':
      return `${exercise.loadValue}% of max, which cannot be computed: no max recorded yet`;
    case 'NOT_RECORDED':
      return `${exercise.loadValue}% of max, target not recorded with this log`;
    default: {
      const _exhaustive: never = target;
      return _exhaustive;
    }
  }
}

export function targetKg(target: Target): number | null {
  return target.kind === 'KG' ? target.value : null;
}

export function loadTypeLabel(type: LoadType): string {
  return { KG: 'kg', PERCENT_OF_MAX: '% of max', RPE: 'RPE' }[type];
}

/** A local calendar date as `yyyy-MM-dd`. */
export function isoDate(date: Date): IsoDate {
  const month = String(date.getMonth() + 1).padStart(2, '0');
  const day = String(date.getDate()).padStart(2, '0');
  return `${date.getFullYear()}-${month}-${day}`;
}

/** The Monday and the Sunday of the week that holds the day `on`, whatever the browser's zone. */
export function weekOf(on: IsoDate): { from: IsoDate; to: IsoDate } {
  const [year, month, day] = on.split('-').map(Number);
  const monday = new Date(year, month - 1, day);
  monday.setDate(monday.getDate() - ((monday.getDay() + 6) % 7));
  const sunday = new Date(monday);
  sunday.setDate(monday.getDate() + 6);
  return { from: isoDate(monday), to: isoDate(sunday) };
}

/** `yyyy-MM-dd` in the app's one day format. */
export function dayLabel(on: IsoDate): string {
  return formatDay(on);
}

/** An instant in the app's one moment format. */
export function instantLabel(instant: string): string {
  return formatMoment(instant);
}
