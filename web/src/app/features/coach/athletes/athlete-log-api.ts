import { HttpClient, HttpParams } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { map, Observable } from 'rxjs';
import { AthleteSession, IsoDate, MaxEntry, SessionExercise } from '../../athlete/athlete-api';

/** `current` holds the latest max of each exercise; `history` every max, newest first. */
export interface AthleteMaxes {
  current: MaxEntry[];
  history: MaxEntry[];
}

/** How a logged set or exercise fell short of the plan, as the API decides it (R9). */
export type Mark = 'LOAD_BELOW_TARGET' | 'REPS_MISSING' | 'RPE_ABOVE_PLAN';

/** One logged set with its own marks. `rpe` is null when the athlete gave none. */
export interface DoneSet {
  kg: number;
  reps: number;
  rpe: number | null;
  marks: Mark[];
}

/** `done` is null until the session is logged; `marks` combines the sets' marks (R9). */
export interface MarkedExercise extends SessionExercise {
  done: DoneSet[] | null;
  marks: Mark[];
}

/** A session as the coach reads it: the athlete's own shape, with what was done and how it fell short. */
export interface CoachSession extends Omit<AthleteSession, 'exercises'> {
  exercises: MarkedExercise[];
}

/** What an athlete the coach follows logged. Both calls answer 404 for any other athlete (R1). */
@Injectable({ providedIn: 'root' })
export class AthleteLogApi {
  private readonly http = inject(HttpClient);

  /**
   * The sessions of the plans this coach assigned, from `from` to `to`, both included, with their
   * logs. 92 days at most.
   */
  sessions(athleteId: string, from: IsoDate, to: IsoDate): Observable<CoachSession[]> {
    const params = new HttpParams().set('from', from).set('to', to);
    return this.http
      .get<{ sessions: CoachSession[] }>(`/api/v1/athletes/${athleteId}/sessions`, { params })
      .pipe(map((body) => body.sessions));
  }

  maxes(athleteId: string): Observable<AthleteMaxes> {
    return this.http.get<AthleteMaxes>(`/api/v1/athletes/${athleteId}/maxes`);
  }
}
