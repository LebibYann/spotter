import { Component, computed, inject, input, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { AthleteSession, LoggedSet, MaxEntry, SessionExercise } from '../../athlete/athlete-api';
import { isoDate, loadTypeLabel } from '../../athlete/session-view';
import { AthleteLogApi } from './athlete-log-api';
import { AppDatePipe } from '../../../shared/app-date.pipe';

const SOURCE_LABELS: Record<MaxEntry['source'], string> = {
  TESTED: 'Tested',
  ESTIMATED: 'Estimated from a set',
};

/** 92 days, both ends included: the most one request takes. */
const DAYS = 92;
/** An athlete can log a session before its planned day, so the latest period reaches a week ahead. */
const DAYS_AHEAD = 7;

function addDays(date: Date, days: number): Date {
  const moved = new Date(date);
  moved.setDate(moved.getDate() + days);
  return moved;
}

/** One exercise of a logged session: what was planned for it, and the sets the athlete did. */
interface LoggedExercise {
  exerciseId: string;
  planned: SessionExercise[];
  sets: LoggedSet[];
}

/** A session may plan one exercise twice, and a set names only its exercise, so group by exercise. */
function byExercise(session: AthleteSession): LoggedExercise[] {
  const ids = new Set(session.exercises.map((exercise) => exercise.exerciseId));
  return Array.from(ids, (exerciseId) => ({
    exerciseId,
    planned: session.exercises.filter((exercise) => exercise.exerciseId === exerciseId),
    sets: session.log?.sets.filter((set) => set.exerciseId === exerciseId) ?? [],
  }));
}

/**
 * What the athlete logged on the plans this coach assigned, newest first and one period at a time,
 * and all their maxes with each one's history. Read only.
 */
@Component({
  selector: 'app-athlete-log',
  imports: [AppDatePipe, MatButtonModule],
  templateUrl: './athlete-log.html',
  styleUrl: './athlete-log.scss',
})
export class AthleteLog {
  readonly athleteId = input.required<string>();
  readonly exerciseNames = input.required<ReadonlyMap<string, string>>();

  private readonly api = inject(AthleteLogApi);
  protected readonly sourceLabels = SOURCE_LABELS;

  /** How many periods back from the latest one. */
  protected readonly back = signal(0);
  protected readonly period = computed(() => {
    const to = addDays(new Date(), DAYS_AHEAD - this.back() * DAYS);
    return { from: isoDate(addDays(to, 1 - DAYS)), to: isoDate(to) };
  });

  protected readonly sessions = rxResource({
    params: () => ({ athleteId: this.athleteId(), ...this.period() }),
    stream: ({ params }) => this.api.sessions(params.athleteId, params.from, params.to),
  });
  protected readonly maxes = rxResource({
    params: () => this.athleteId(),
    stream: ({ params }) => this.api.maxes(params),
  });

  protected readonly logged = computed(() =>
    (this.sessions.hasValue() ? this.sessions.value() : [])
      .flatMap((session) =>
        session.log ? [{ session, log: session.log, exercises: byExercise(session) }] : [],
      )
      .reverse(),
  );

  protected readonly currentMaxes = computed(() => {
    if (!this.maxes.hasValue()) return [];
    const { current, history } = this.maxes.value();
    return current
      .map((max) => ({
        max,
        name: this.name(max.exerciseId),
        history: history.filter((entry) => entry.exerciseId === max.exerciseId),
      }))
      .sort((a, b) => a.name.localeCompare(b.name));
  });

  protected name(exerciseId: string): string {
    return this.exerciseNames().get(exerciseId) ?? 'Unknown exercise';
  }

  /** The load as planned: a % of max stays a % of max, since the max may have changed since. */
  protected load(exercise: SessionExercise): string {
    if (exercise.loadType === 'RPE') return `RPE ${exercise.loadValue}`;
    const unit = loadTypeLabel(exercise.loadType);
    return `${exercise.loadValue} ${unit}`;
  }
}
