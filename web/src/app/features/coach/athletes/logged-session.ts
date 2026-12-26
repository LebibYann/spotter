import { Component, computed, input } from '@angular/core';
import { ExerciseType } from '../exercises/exercise-api';
import { CoachSession, DoneSet, Mark, MarkedExercise } from './athlete-log-api';
import { exerciseName } from '../../athlete/session-view';

const MARK_LABELS: Record<Mark, string> = {
  LOAD_BELOW_TARGET: 'load below target',
  REPS_MISSING: 'reps missing',
  RPE_ABOVE_PLAN: 'RPE above plan',
};

/** A bodyweight exercise the program plans at this load has no added weight: BW alone. */
const NO_ADDED_LOAD_KG = 0.01;

function markLabels(marks: readonly Mark[]): string {
  return marks.map((mark) => MARK_LABELS[mark]).join(', ');
}

function isBodyweight(type: ExerciseType | null): boolean {
  return type === 'BODYWEIGHT';
}

/** "112.5 kg", or "BW" and "BW + 10 kg" for a bodyweight exercise. A no-break space keeps a figure with its unit. */
function kilograms(type: ExerciseType | null, kg: number): string {
  const load = `${kg}\u00a0kg`;
  if (!isBodyweight(type)) return load;
  return kg > NO_ADDED_LOAD_KG ? `BW + ${load}` : 'BW';
}

/**
 * The load to aim for, in the words the page uses everywhere: the kilograms the API computed, an RPE, or
 * why there is no number. It never shows a number the API did not give (R3).
 */
export function loadText(exercise: MarkedExercise): string {
  const { target, loadValue, type } = exercise;
  switch (target.kind) {
    case 'KG':
      return kilograms(type, target.value);
    case 'RPE':
      return `RPE ${target.value}`;
    case 'NO_MAX':
      return `${loadValue} % of max, no max yet`;
    case 'NOT_RECORDED':
      return `${loadValue} % of max, target not recorded`;
    default: {
      const _exhaustive: never = target;
      return _exhaustive;
    }
  }
}

/** What was planned: sets, reps and the load. */
export function plannedText(exercise: MarkedExercise): string {
  return `${exercise.sets} × ${exercise.reps} · ${loadText(exercise)}`;
}

/** One logged set as the coach reads it: "112.5 kg × 5", or "BW × 8" for a bodyweight set with no load. */
export function setText(type: ExerciseType | null, set: DoneSet): string {
  return `${kilograms(type, set.kg)} × ${set.reps}`;
}

interface SetView {
  text: string;
  rpe: number | null;
  short: boolean;
  why: string;
}

interface ExerciseRow {
  name: string;
  planned: string;
  sets: SetView[];
  /** What fell short for the exercise as a whole, in words. Empty when nothing did. */
  shortfall: string;
}

/**
 * A logged session: each exercise with what was planned beside what was done. The marks come from the
 * API (R9); this component only words them. A short set carries an icon and its reason, so the
 * shortfall does not rest on colour.
 */
@Component({
  selector: 'app-logged-session',
  templateUrl: './logged-session.html',
  styleUrl: './logged-session.scss',
})
export class LoggedSession {
  readonly session = input.required<CoachSession>();

  protected readonly rows = computed<ExerciseRow[]>(() =>
    this.session().exercises.map((exercise) => ({
      name: exerciseName(exercise),
      planned: plannedText(exercise),
      sets: (exercise.done ?? []).map((set) => ({
        text: setText(exercise.type, set),
        rpe: set.rpe,
        short: set.marks.length > 0,
        why: markLabels(set.marks),
      })),
      shortfall: markLabels(exercise.marks),
    })),
  );
}
