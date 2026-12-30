import { CoachSession, DoneSet, Mark, MarkedExercise } from './athlete-log-api';

/** Invented sessions, as the coach's sessions endpoint answers them. */

export const SQUAT = 'e1';
export const OHP = 'e2';
export const PULL = 'e3';

export function doneSet(
  kg: number,
  reps: number,
  marks: Mark[] = [],
  rpe: number | null = 8,
): DoneSet {
  return { kg, reps, rpe, marks };
}

export function exercise(overrides: Partial<MarkedExercise> = {}): MarkedExercise {
  return {
    exerciseId: SQUAT,
    name: 'Back Squat',
    type: 'WEIGHTED',
    sets: 3,
    reps: 5,
    restSeconds: 180,
    loadType: 'PERCENT_OF_MAX',
    loadValue: 75,
    note: null,
    target: { kind: 'KG', value: 112.5 },
    done: null,
    marks: [],
    ...overrides,
  };
}

export function coachSession(
  id: string,
  on: string,
  exercises: MarkedExercise[],
  logged = true,
): CoachSession {
  return {
    id,
    programId: 'p1',
    version: 2,
    week: 1,
    session: 1,
    on,
    editedByHand: false,
    movedToVersion: null,
    title: null,
    note: null,
    exercises,
    log: logged
      ? {
          plannedSessionId: id,
          version: 2,
          sets: [],
          loggedAt: `${on}T18:30:00Z`,
          correctedAt: null,
          correctableUntil: `${on}T23:59:00Z`,
        }
      : null,
  };
}

/** A session with a squat on plan, an overhead press short on its last set, and bodyweight pull-ups. */
export function shortSession(id = 'x1', on = '2026-12-10'): CoachSession {
  return coachSession(id, on, [
    exercise({ done: [doneSet(112.5, 5), doneSet(112.5, 5), doneSet(112.5, 5)] }),
    exercise({
      exerciseId: OHP,
      name: 'Overhead Press',
      sets: 4,
      reps: 6,
      target: { kind: 'KG', value: 49 },
      done: [doneSet(50, 6), doneSet(50, 6), doneSet(50, 6), doneSet(50, 4, ['REPS_MISSING'], 9)],
      marks: ['REPS_MISSING'],
    }),
    exercise({
      exerciseId: PULL,
      name: 'Pull-Up',
      type: 'BODYWEIGHT',
      sets: 3,
      reps: 8,
      loadType: 'RPE',
      loadValue: 8,
      target: { kind: 'RPE', value: 8 },
      done: [doneSet(0, 8), doneSet(0, 8), doneSet(0, 8)],
    }),
  ]);
}
