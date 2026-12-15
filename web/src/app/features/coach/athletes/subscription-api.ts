import { HttpClient, HttpParams } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';

export type SubscriptionStatus = 'PENDING' | 'ACTIVE' | 'DECLINED' | 'ENDED';

/** An athlete's subscription to the calling coach (D30). The dates a status has not reached are null. */
export interface Subscription {
  id: string;
  coachId: string;
  coachName: string;
  athleteId: string;
  athleteName: string;
  status: SubscriptionStatus;
  requestedAt: string;
  startedAt: string | null;
  declinedAt: string | null;
  endedAt: string | null;
}

@Injectable({ providedIn: 'root' })
export class SubscriptionApi {
  private readonly http = inject(HttpClient);

  list(status: SubscriptionStatus): Observable<Subscription[]> {
    return this.http.get<Subscription[]>('/api/v1/coach/subscriptions', {
      params: new HttpParams().set('status', status),
    });
  }

  /** Answers 409 when the coach already has their maximum of athletes. */
  accept(id: string): Observable<Subscription> {
    return this.http.post<Subscription>(`/api/v1/coach/subscriptions/${id}/accept`, null);
  }

  decline(id: string): Observable<Subscription> {
    return this.http.post<Subscription>(`/api/v1/coach/subscriptions/${id}/decline`, null);
  }

  end(id: string): Observable<Subscription> {
    return this.http.post<Subscription>(`/api/v1/subscriptions/${id}/end`, null);
  }
}
