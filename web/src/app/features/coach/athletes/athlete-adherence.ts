import { Component, computed, inject, input } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { AppDatePipe } from '../../../shared/app-date.pipe';
import { formatDay, formatWeekday } from '../../../shared/dates';
import { Adherence, AdherenceApi, SessionAdherence } from './adherence-api';
import { groupBy } from './group-by';

/** What names a cycle to the coach: the program assigned and the date of its first session. */
export interface CycleName {
  program: string;
  from: string;
}

/** What one cell of the strip says. Each has its own icon and label, so none rests on colour. */
export type CellKind = 'done' | 'short' | 'missed' | 'today' | 'upcoming';

export const CELL_LABELS: Record<CellKind, string> = {
  done: 'Done',
  short: 'Short',
  missed: 'Missed',
  today: 'Today',
  upcoming: 'To come',
};

/**
 * The API gives a status to a session that is done or missed (D47). A session without one is today or
 * to come, which a plain comparison with the API's today tells apart.
 */
export function cellKind(
  session: Pick<SessionAdherence, 'on' | 'status'>,
  today: string,
): CellKind {
  switch (session.status) {
    case 'DONE':
      return 'done';
    case 'SHORT':
      return 'short';
    case 'MISSED':
      return 'missed';
    case null:
      return session.on === today ? 'today' : 'upcoming';
    default: {
      const _exhaustive: never = session.status;
      return _exhaustive;
    }
  }
}

interface Cell {
  id: string;
  on: string;
  weekday: string;
  kind: CellKind;
  edited: boolean;
}

interface WeekView {
  week: number;
  /** Done over planned for the week, from the API. Null while nothing in it counts. */
  counts: Adherence | null;
  cells: Cell[];
}

interface BlockView {
  assignmentId: string;
  name: CycleName | undefined;
  counts: Adherence | null;
  weeks: WeekView[];
  /** The days the athlete did not log, as the API's `MISSED` says. */
  missed: string[];
}

/**
 * Is the athlete on track? One block per cycle: how many sessions are done, and a strip with one cell
 * per planned session. The statuses come from the API (R5, D47); this component places them.
 */
@Component({
  selector: 'app-athlete-adherence',
  imports: [AppDatePipe],
  templateUrl: './athlete-adherence.html',
  styleUrl: './athlete-adherence.scss',
})
export class AthleteAdherenceStrip {
  readonly athleteId = input.required<string>();
  /** The API's today (D44), as `yyyy-MM-dd`. */
  readonly today = input.required<string>();
  /** By assignment id. */
  readonly cycleNames = input.required<ReadonlyMap<string, CycleName>>();
  /** The ids of the planned sessions the coach edited by hand for this athlete. */
  readonly edited = input.required<ReadonlySet<string>>();

  private readonly api = inject(AdherenceApi);
  protected readonly report = rxResource({
    params: () => this.athleteId(),
    stream: ({ params }) => this.api.report(params),
  });
  protected readonly labels = CELL_LABELS;
  protected readonly legend = Object.keys(CELL_LABELS) as CellKind[];

  /** The latest block first. */
  protected readonly blocks = computed<BlockView[]>(() => {
    if (!this.report.hasValue()) return [];
    const { cycles, sessions } = this.report.value();
    const byCycle = groupBy(sessions, (session) => session.assignmentId);
    const now = new Date();
    return Array.from(byCycle, ([assignmentId, planned]) => {
      const cycle = cycles.find((found) => found.assignmentId === assignmentId);
      const weeks = Array.from(
        groupBy(planned, (session) => session.week),
        ([week, inWeek]): WeekView => ({
          week,
          counts: cycle?.weeks.find((found) => found.week === week) ?? null,
          cells: inWeek.map((session) => ({
            id: session.plannedSessionId,
            on: session.on,
            weekday: formatWeekday(session.on),
            kind: cellKind(session, this.today()),
            edited: this.edited().has(session.plannedSessionId),
          })),
        }),
      );
      return {
        assignmentId,
        name: this.cycleNames().get(assignmentId),
        counts: cycle ?? null,
        weeks,
        missed: planned
          .filter((session) => session.status === 'MISSED')
          .map((session) => formatDay(session.on, now)),
      };
    }).reverse();
  });

  protected describe(cell: Cell): string {
    const base = `${formatDay(cell.on)}, ${CELL_LABELS[cell.kind].toLowerCase()}`;
    return cell.edited ? `${base}, edited by hand` : base;
  }
}
