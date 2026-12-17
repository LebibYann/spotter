import { inject, Injectable } from '@angular/core';
import { catchError, map, Observable, of } from 'rxjs';
import { ExerciseApi } from '../coach/exercises/exercise-api';

export type ExerciseNameMap = ReadonlyMap<string, string>;

/**
 * The names of the exercises an athlete can list: the shared library. A max carries only an exercise
 * id, and the API does not list a coach's own exercises to an athlete, so an id may have no name.
 * Names are a convenience: when the list fails, the maxes page still works with the fallback label.
 */
@Injectable({ providedIn: 'root' })
export class ExerciseNames {
  private readonly api = inject(ExerciseApi);

  load(): Observable<ExerciseNameMap> {
    return this.api.list('').pipe(
      map(
        (exercises): ExerciseNameMap =>
          new Map(exercises.map((exercise) => [exercise.id, exercise.name])),
      ),
      catchError(() => of<ExerciseNameMap>(new Map())),
    );
  }
}

/** The name of an exercise, or a label by its place in the list when the athlete cannot read its name. */
export function exerciseLabel(
  names: ExerciseNameMap | undefined,
  id: string,
  position: number,
): string {
  return names?.get(id) ?? `Exercise ${position + 1}`;
}
