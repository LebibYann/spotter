import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { PlannedExercise, PlannedSessionInput } from '../programs/program-api';

/**
 * One session of an athlete's plan. `logged` sessions keep what was planned (R2); `editedByHand`
 * sessions stay as edited when a new version comes (D31).
 */
export interface AthleteSession {
  id: string;
  /** The assignment the session comes from: what adherence calls a cycle. */
  assignmentId: string;
  programId: string;
  version: number;
  week: number;
  session: number;
  /** The planned date, as `yyyy-mm-dd`. */
  on: string;
  /** The coach's title and note, or null. */
  title: string | null;
  note: string | null;
  exercises: PlannedExercise[];
  logged: boolean;
  editedByHand: boolean;
}

/** `outdatedEdits` lists the sessions edited by hand before their program's latest version. */
export interface CoachPlan {
  sessions: AthleteSession[];
  outdatedEdits: string[];
}

export interface Assignment {
  id: string;
  athleteId: string;
  programId: string;
  version: number;
  startOn: string;
}

export type SessionInput = PlannedSessionInput;

@Injectable({ providedIn: 'root' })
export class AthletePlanApi {
  private readonly http = inject(HttpClient);

  /** Answers 404 for an athlete the coach does not coach (R1). */
  plan(athleteId: string): Observable<CoachPlan> {
    return this.http.get<CoachPlan>(`/api/v1/athletes/${athleteId}/plan`);
  }

  /** Answers 409 when the athlete logged the session. */
  editSession(
    athleteId: string,
    sessionId: string,
    session: SessionInput,
  ): Observable<AthleteSession> {
    return this.http.put<AthleteSession>(this.sessionUrl(athleteId, sessionId), session);
  }

  /** Answers 409 when the athlete logged the session. */
  dropEdit(athleteId: string, sessionId: string): Observable<void> {
    return this.http.delete<void>(this.sessionUrl(athleteId, sessionId));
  }

  /** Answers 409 when the program has no published version. */
  assign(
    programId: string,
    athleteIds: string[],
    startOn: string,
  ): Observable<{ assignments: Assignment[] }> {
    return this.http.post<{ assignments: Assignment[] }>(
      `/api/v1/programs/${programId}/assignments`,
      { athleteIds, startOn },
    );
  }

  private sessionUrl(athleteId: string, sessionId: string): string {
    return `/api/v1/athletes/${athleteId}/plan/sessions/${sessionId}`;
  }
}
