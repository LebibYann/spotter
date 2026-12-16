import { HttpClient, HttpParams } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { map, Observable } from 'rxjs';
import { AthleteSession, IsoDate, MaxEntry } from '../../athlete/athlete-api';

/** `current` holds the latest max of each exercise; `history` every max, newest first. */
export interface AthleteMaxes {
  current: MaxEntry[];
  history: MaxEntry[];
}

/** What an athlete the coach follows logged. Both calls answer 404 for any other athlete (R1). */
@Injectable({ providedIn: 'root' })
export class AthleteLogApi {
  private readonly http = inject(HttpClient);

  /**
   * The sessions of the plans this coach assigned, from `from` to `to`, both included, with their
   * logs. 92 days at most.
   */
  sessions(athleteId: string, from: IsoDate, to: IsoDate): Observable<AthleteSession[]> {
    const params = new HttpParams().set('from', from).set('to', to);
    return this.http
      .get<{ sessions: AthleteSession[] }>(`/api/v1/athletes/${athleteId}/sessions`, { params })
      .pipe(map((body) => body.sessions));
  }

  maxes(athleteId: string): Observable<AthleteMaxes> {
    return this.http.get<AthleteMaxes>(`/api/v1/athletes/${athleteId}/maxes`);
  }
}
