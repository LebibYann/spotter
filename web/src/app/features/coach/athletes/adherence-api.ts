import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';

/** Sessions done over sessions planned (R5). */
export interface Adherence {
  done: number;
  planned: number;
}

/** A week of a cycle, numbered from 1 from the assignment's start. */
export interface WeekAdherence extends Adherence {
  week: number;
}

/** One cycle: for now, one assignment of a program. */
export interface CycleAdherence extends Adherence {
  assignmentId: string;
  weeks: WeekAdherence[];
}

/** How one planned session turned out (D47). A week's `done` counts its `DONE` and `SHORT` sessions. */
export type AdherenceStatus = 'DONE' | 'SHORT' | 'MISSED';

/** `status` is null for a session today or later that is not done yet. */
export interface SessionAdherence {
  plannedSessionId: string;
  assignmentId: string;
  week: number;
  /** The planned date, as `yyyy-mm-dd`. */
  on: string;
  status: AdherenceStatus | null;
}

/** `sessions` lists every planned session of the coach's plans, in date order. */
export interface AdherenceReport {
  cycles: CycleAdherence[];
  sessions: SessionAdherence[];
}

@Injectable({ providedIn: 'root' })
export class AdherenceApi {
  private readonly http = inject(HttpClient);

  /**
   * The cycles of the plans this coach assigned, and each planned session with its status. A cycle or a
   * week with nothing counted yet is left out of `cycles`. Answers 404 for an athlete the coach does
   * not coach (R1).
   */
  report(athleteId: string): Observable<AdherenceReport> {
    return this.http.get<AdherenceReport>(`/api/v1/athletes/${athleteId}/adherence`);
  }
}
