import { HttpClient, HttpParams } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { map, Observable } from 'rxjs';
import { ExerciseType } from '../coach/exercises/exercise-api';

/** A date as the API writes it: `yyyy-MM-dd`. */
export type IsoDate = string;

export type LoadType = 'KG' | 'PERCENT_OF_MAX' | 'RPE';

/**
 * The load to aim for, computed by the API (R3). `NO_MAX`: a % of max on an exercise with no max, so
 * there is no number to show. `NOT_RECORDED`: a % of max in a log made before the API stored targets.
 */
export type Target =
  | { kind: 'KG'; value: number }
  | { kind: 'RPE'; value: number }
  | { kind: 'NO_MAX'; value: null }
  | { kind: 'NOT_RECORDED'; value: null };

export interface SessionExercise {
  exerciseId: string;
  /** Null, like `type`, once the coach has deleted the exercise. */
  name: string | null;
  type: ExerciseType | null;
  sets: number;
  reps: number;
  restSeconds: number;
  loadType: LoadType;
  loadValue: number;
  /** The coach's note on the exercise, or null. */
  note: string | null;
  target: Target;
}

export interface LoggedSet {
  exerciseId: string;
  kg: number;
  reps: number;
  rpe: number;
}

/** `correctableUntil` is when the 72 h window closes (R6); at that instant the log is locked. */
export interface SessionLog {
  plannedSessionId: string;
  version: number;
  sets: LoggedSet[];
  loggedAt: string;
  correctedAt: string | null;
  correctableUntil: string;
}

export interface AthleteSession {
  id: string;
  programId: string;
  version: number;
  week: number;
  session: number;
  on: IsoDate;
  editedByHand: boolean;
  /** The version a publication moved this upcoming session to, or null (D38). */
  movedToVersion: number | null;
  /** The coach's title and note for the session, or null. */
  title: string | null;
  note: string | null;
  exercises: SessionExercise[];
  log: SessionLog | null;
}

export type MaxSource = 'TESTED' | 'ESTIMATED';

export interface MaxEntry {
  exerciseId: string;
  kg: number;
  on: IsoDate;
  source: MaxSource;
}

export interface TestedMax {
  exerciseId: string;
  kg: number;
  testedOn: IsoDate;
}

const SESSIONS_URL = '/api/v1/athlete/sessions';
const MAXES_URL = '/api/v1/athlete/maxes';

@Injectable({ providedIn: 'root' })
export class SessionApi {
  private readonly http = inject(HttpClient);

  /** The athlete's planned sessions from `from` to `to`, both included. The API takes 92 days at most. */
  sessions(from: IsoDate, to: IsoDate): Observable<AthleteSession[]> {
    const params = new HttpParams().set('from', from).set('to', to);
    return this.http
      .get<{ sessions: AthleteSession[] }>(SESSIONS_URL, { params })
      .pipe(map((body) => body.sessions));
  }

  log(plannedSessionId: string, sets: LoggedSet[]): Observable<SessionLog> {
    return this.http.post<SessionLog>(`${SESSIONS_URL}/${plannedSessionId}/log`, { sets });
  }

  correct(plannedSessionId: string, sets: LoggedSet[]): Observable<SessionLog> {
    return this.http.put<SessionLog>(`${SESSIONS_URL}/${plannedSessionId}/log`, { sets });
  }
}

@Injectable({ providedIn: 'root' })
export class MaxApi {
  private readonly http = inject(HttpClient);

  /** The latest max of each exercise that has one. */
  current(): Observable<MaxEntry[]> {
    return this.http.get<MaxEntry[]>(MAXES_URL);
  }

  /** Every max of one exercise, newest first. */
  history(exerciseId: string): Observable<MaxEntry[]> {
    return this.http.get<MaxEntry[]>(`${MAXES_URL}/${exerciseId}`);
  }

  recordTest(test: TestedMax): Observable<MaxEntry> {
    return this.http.post<MaxEntry>(MAXES_URL, test);
  }
}
