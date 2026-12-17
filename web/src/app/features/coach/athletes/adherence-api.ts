import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { map, Observable } from 'rxjs';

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

@Injectable({ providedIn: 'root' })
export class AdherenceApi {
  private readonly http = inject(HttpClient);

  /**
   * The cycles of the plans this coach assigned. A cycle or a week with nothing counted yet is left
   * out. Answers 404 for an athlete the coach does not coach (R1).
   */
  cycles(athleteId: string): Observable<CycleAdherence[]> {
    return this.http
      .get<{ cycles: CycleAdherence[] }>(`/api/v1/athletes/${athleteId}/adherence`)
      .pipe(map((body) => body.cycles));
  }
}
