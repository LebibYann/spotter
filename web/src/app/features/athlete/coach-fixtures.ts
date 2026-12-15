import { CoachProfile, Subscription } from './coach-api';

export const NORA: CoachProfile = {
  id: 'c1',
  name: 'Nora Strong',
  bio: 'Powerlifting for 12 years.',
  sports: ['Powerlifting', 'Weightlifting'],
  takesSubscriptions: true,
};

export const FULL: CoachProfile = {
  id: 'c2',
  name: 'Omar Endurance',
  bio: '',
  sports: ['Running'],
  takesSubscriptions: false,
};

export function subscription(overrides: Partial<Subscription> = {}): Subscription {
  return {
    id: 's1',
    coachId: NORA.id,
    coachName: NORA.name,
    athleteId: 'a1',
    athleteName: 'Sam Lifter',
    status: 'PENDING',
    requestedAt: '2026-12-15T10:00:00Z',
    startedAt: null,
    declinedAt: null,
    endedAt: null,
    ...overrides,
  };
}
