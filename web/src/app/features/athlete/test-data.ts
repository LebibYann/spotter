import { AthleteSession, SessionExercise } from './athlete-api';

export const SQUAT = 'e1000000-0000-4000-8000-000000000001';
export const BENCH = 'e1000000-0000-4000-8000-000000000002';
export const ROW = 'e1000000-0000-4000-8000-000000000003';

export const SHARED_EXERCISES = [
  { id: SQUAT, name: 'Back Squat', type: 'WEIGHTED', shared: true },
  { id: BENCH, name: 'Bench Press', type: 'WEIGHTED', shared: true },
];

export function exercise(overrides: Partial<SessionExercise> = {}): SessionExercise {
  return {
    exerciseId: SQUAT,
    name: 'Back Squat',
    type: 'WEIGHTED',
    sets: 3,
    reps: 5,
    restSeconds: 120,
    loadType: 'KG',
    loadValue: 80,
    note: null,
    target: { kind: 'KG', value: 80 },
    ...overrides,
  };
}

export function session(overrides: Partial<AthleteSession> = {}): AthleteSession {
  return {
    id: 's1000000-0000-4000-8000-000000000001',
    programId: 'p1000000-0000-4000-8000-000000000001',
    version: 1,
    week: 2,
    session: 1,
    on: '2026-12-15',
    editedByHand: false,
    movedToVersion: null,
    title: null,
    note: null,
    exercises: [exercise()],
    log: null,
    ...overrides,
  };
}
