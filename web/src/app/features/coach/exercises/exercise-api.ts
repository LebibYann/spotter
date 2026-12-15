import { HttpClient, HttpParams } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';

export const EXERCISE_TYPES = ['WEIGHTED', 'BODYWEIGHT', 'TIMED'] as const;
export type ExerciseType = (typeof EXERCISE_TYPES)[number];

export const EXERCISE_TYPE_LABELS: Record<ExerciseType, string> = {
  WEIGHTED: 'Weighted',
  BODYWEIGHT: 'Bodyweight',
  TIMED: 'Timed',
};

/** `shared` exercises belong to the shared library: a coach reads them and cannot change them. */
export interface Exercise {
  id: string;
  name: string;
  type: ExerciseType;
  shared: boolean;
}

export interface ExerciseDraft {
  name: string;
  type: ExerciseType | null;
}

const EXERCISES_URL = '/api/v1/exercises';

@Injectable({ providedIn: 'root' })
export class ExerciseApi {
  private readonly http = inject(HttpClient);

  list(query: string): Observable<Exercise[]> {
    return this.http.get<Exercise[]>(EXERCISES_URL, { params: new HttpParams().set('query', query) });
  }

  create(draft: ExerciseDraft): Observable<{ id: string }> {
    return this.http.post<{ id: string }>(EXERCISES_URL, draft);
  }

  update(id: string, draft: ExerciseDraft): Observable<Exercise> {
    return this.http.put<Exercise>(`${EXERCISES_URL}/${id}`, draft);
  }

  delete(id: string): Observable<void> {
    return this.http.delete<void>(`${EXERCISES_URL}/${id}`);
  }
}
