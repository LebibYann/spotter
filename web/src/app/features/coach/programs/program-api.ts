import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';

/** How a planned exercise expresses its load (D8). */
export const LOAD_TYPES = ['KG', 'PERCENT_OF_MAX', 'RPE'] as const;
export type LoadType = (typeof LOAD_TYPES)[number];

export const LOAD_TYPE_LABELS: Record<LoadType, string> = {
  KG: 'kg',
  PERCENT_OF_MAX: '% of max',
  RPE: 'RPE',
};

/** The longest title and notes the API takes, in characters. */
export const NOTE_LIMITS = { title: 80, sessionNote: 1000, exerciseNote: 500 } as const;

/** `note` is the coach's text for the athlete, or null. */
export interface PlannedExercise {
  exerciseId: string;
  sets: number;
  reps: number;
  restSeconds: number;
  loadType: LoadType;
  loadValue: number;
  note: string | null;
}

/** `title` and `note` are the coach's, or null: content saved before they existed has neither. */
export interface PlannedSession {
  title: string | null;
  note: string | null;
  exercises: PlannedExercise[];
}

export interface Week {
  sessions: PlannedSession[];
}

/** The draft as read, and as written back with the revision it was read at. */
export interface Draft {
  revision: number;
  weeks: Week[];
}

/** What the editor sends: a field the coach left empty is null, and the API says which one is invalid. */
export type PlannedExerciseInput = { [K in keyof PlannedExercise]: PlannedExercise[K] | null };

/** A session as the editors send it. */
export type PlannedSessionInput = Omit<PlannedSession, 'exercises'> & {
  exercises: PlannedExerciseInput[];
};

export interface DraftInput {
  revision: number;
  weeks: { sessions: PlannedSessionInput[] }[];
}

export type ProgramStatus = 'DRAFT' | 'PUBLISHED';

/** `latestVersion` is null until the first publication. */
export interface ProgramSummary {
  id: string;
  name: string;
  status: ProgramStatus;
  latestVersion: number | null;
}

export interface VersionSummary {
  number: number;
  publishedAt: string;
}

export interface ProgramDetail {
  id: string;
  name: string;
  status: ProgramStatus;
  draft: Draft;
  versions: VersionSummary[];
}

/** A published version: frozen, never changed (D6). */
export interface Version extends VersionSummary {
  weeks: Week[];
}

const PROGRAMS_URL = '/api/v1/programs';

@Injectable({ providedIn: 'root' })
export class ProgramApi {
  private readonly http = inject(HttpClient);

  list(): Observable<ProgramSummary[]> {
    return this.http.get<ProgramSummary[]>(PROGRAMS_URL);
  }

  create(name: string): Observable<{ id: string }> {
    return this.http.post<{ id: string }>(PROGRAMS_URL, { name });
  }

  get(id: string): Observable<ProgramDetail> {
    return this.http.get<ProgramDetail>(`${PROGRAMS_URL}/${id}`);
  }

  /** Answers 409 when the draft changed since `draft.revision`. */
  saveDraft(id: string, draft: DraftInput): Observable<Draft> {
    return this.http.put<Draft>(`${PROGRAMS_URL}/${id}/draft`, draft);
  }

  /** Answers 409 when this draft revision is already published. */
  publish(id: string): Observable<Version> {
    return this.http.post<Version>(`${PROGRAMS_URL}/${id}/versions`, null);
  }

  version(id: string, number: number): Observable<Version> {
    return this.http.get<Version>(`${PROGRAMS_URL}/${id}/versions/${number}`);
  }
}
