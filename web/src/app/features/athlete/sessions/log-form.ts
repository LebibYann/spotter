import {
  AbstractControl,
  FormControl,
  FormGroup,
  ValidationErrors,
  ValidatorFn,
  Validators,
} from '@angular/forms';
import { FieldError } from '../../../core/api/problem-details';
import { AthleteSession, LoggedSet, SessionExercise } from '../athlete-api';
import { exerciseName, targetKg } from '../session-view';

export type SetGroup = FormGroup<{
  kg: FormControl<number | null>;
  reps: FormControl<number | null>;
  rpe: FormControl<number | null>;
}>;

/** One planned exercise with the sets the athlete is about to log or correct. */
export interface ExerciseDraft {
  exercise: SessionExercise;
  sets: SetGroup[];
}

/** The API's limits, so a mistake shows before the request. The API still judges every value. */
export const LIMITS = { maxKg: 9999.99, maxReps: 100, minRpe: 1, maxRpe: 10 } as const;

function multipleOf(step: number): ValidatorFn {
  return (control: AbstractControl): ValidationErrors | null => {
    const value = control.value as number | null;
    if (value === null) return null;
    const quotient = value / step;
    return Math.abs(quotient - Math.round(quotient)) < 1e-9 ? null : { step: { step } };
  };
}

function setGroup(values: {
  kg: number | null;
  reps: number | null;
  rpe: number | null;
}): SetGroup {
  return new FormGroup({
    kg: new FormControl(values.kg, [
      Validators.required,
      Validators.min(0),
      Validators.max(LIMITS.maxKg),
      multipleOf(0.01),
    ]),
    reps: new FormControl(values.reps, [
      Validators.required,
      Validators.min(0),
      Validators.max(LIMITS.maxReps),
      multipleOf(1),
    ]),
    rpe: new FormControl(values.rpe, [
      Validators.required,
      Validators.min(LIMITS.minRpe),
      Validators.max(LIMITS.maxRpe),
      multipleOf(0.5),
    ]),
  });
}

/**
 * The sets to fill in. A session not yet logged prefills each set from the plan: the planned reps, and
 * the load when the plan gives one. A load that cannot be computed, or an RPE the athlete has yet to
 * give, stays empty: nothing is invented. A logged session starts from what was logged.
 */
export function draftOf(session: AthleteSession): ExerciseDraft[] {
  const log = session.log;
  return session.exercises.map((exercise) => {
    if (log) {
      const logged = log.sets.filter((set) => set.exerciseId === exercise.exerciseId);
      return { exercise, sets: logged.map((set) => setGroup(set)) };
    }
    const planned = {
      kg: targetKg(exercise.target),
      reps: exercise.reps,
      rpe: exercise.target.kind === 'RPE' ? exercise.target.value : null,
    };
    return { exercise, sets: Array.from({ length: exercise.sets }, () => setGroup(planned)) };
  });
}

/** What is kept of a draft: the values of every set, in order, and the exercise each belongs to. */
export type StoredDraft = {
  exerciseId: string;
  sets: { kg: number | null; reps: number | null; rpe: number | null }[];
}[];

export function storedOf(draft: readonly ExerciseDraft[]): StoredDraft {
  return draft.map(({ exercise, sets }) => ({
    exerciseId: exercise.exerciseId,
    sets: sets.map((set) => set.getRawValue()),
  }));
}

/**
 * Puts typed values back into the sets the session built. A block that no longer matches (another
 * exercise, or another number of sets) keeps what the session gave it: nothing is guessed.
 */
export function restore(draft: readonly ExerciseDraft[], stored: StoredDraft): void {
  draft.forEach(({ exercise, sets }, index) => {
    const kept = stored[index];
    if (kept?.exerciseId !== exercise.exerciseId || kept.sets.length !== sets.length) return;
    sets.forEach((set, n) => {
      const values = kept.sets[n];
      if (values) set.setValue(values);
    });
  });
}

export function isValid(draft: readonly ExerciseDraft[]): boolean {
  return draft.every(({ sets }) => sets.every((set) => set.valid));
}

export function touchAll(draft: readonly ExerciseDraft[]): void {
  draft.forEach(({ sets }) => sets.forEach((set) => set.markAllAsTouched()));
}

/** The request body, or nothing while a set is invalid or incomplete. */
export function toLoggedSets(draft: readonly ExerciseDraft[]): LoggedSet[] | null {
  if (!isValid(draft)) return null;
  const sets: LoggedSet[] = [];
  for (const { exercise, sets: groups } of draft) {
    for (const group of groups) {
      const { kg, reps, rpe } = group.getRawValue();
      if (kg === null || reps === null || rpe === null) return null;
      sets.push({ exerciseId: exercise.exerciseId, kg, reps, rpe });
    }
  }
  return sets.length > 0 ? sets : null;
}

/** The words for each field of a set, as the form labels them. */
const SET_FIELDS = { kg: 'kg', reps: 'reps', rpe: 'RPE' } as const;
type SetField = keyof typeof SET_FIELDS;
const isSetField = (name: string): name is SetField => Object.hasOwn(SET_FIELDS, name);

/**
 * What the API refused, as the athlete sees it: the API names a field `sets[i].rpe`, where `i` counts
 * the sets in the order `toLoggedSets` sent them, across exercises. Any other field keeps its name.
 */
export function describeRefusal(
  draft: readonly ExerciseDraft[],
  { field, message }: FieldError,
): string {
  const [, index, name] = /^sets\[(\d+)\]\.(\w+)$/.exec(field) ?? [];
  if (index !== undefined && name !== undefined && isSetField(name)) {
    let remaining = Number(index);
    for (const { exercise, sets } of draft) {
      if (remaining < sets.length) {
        return `${exerciseName(exercise)} set ${remaining + 1}: ${SET_FIELDS[name]} ${message}.`;
      }
      remaining -= sets.length;
    }
  }
  return `${field} ${message}.`;
}
