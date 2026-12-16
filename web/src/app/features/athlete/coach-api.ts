import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { catchError, Observable, of } from 'rxjs';

/** A coach's public entry in the directory (D29). */
export interface CoachProfile {
  id: string;
  name: string;
  bio: string;
  sports: string[];
  takesSubscriptions: boolean;
}

export interface Paged<T> {
  items: T[];
  page: number;
  size: number;
  total: number;
}

export type SubscriptionStatus = 'PENDING' | 'ACTIVE' | 'DECLINED' | 'ENDED';

/** The dates a subscription has not reached are null. */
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

export const DIRECTORY_PAGE_SIZE = 20;

const COACHES_URL = '/api/v1/coaches';

@Injectable({ providedIn: 'root' })
export class CoachApi {
  private readonly http = inject(HttpClient);

  search(query: string, page: number): Observable<Paged<CoachProfile>> {
    return this.http.get<Paged<CoachProfile>>(COACHES_URL, {
      params: { query, page, size: DIRECTORY_PAGE_SIZE },
    });
  }

  profile(id: string): Observable<CoachProfile> {
    return this.http.get<CoachProfile>(`${COACHES_URL}/${id}`);
  }

  /** Answers 409 when the coach takes none, is full, or the athlete already asked. */
  subscribe(coachId: string): Observable<Subscription> {
    return this.http.post<Subscription>(`${COACHES_URL}/${coachId}/subscriptions`, null);
  }

  /** The active subscription, else the latest pending one, else null (the API answers 404). */
  current(): Observable<Subscription | null> {
    return this.http.get<Subscription>('/api/v1/athlete/subscription').pipe(
      catchError((error: unknown) => {
        if (error instanceof HttpErrorResponse && error.status === 404) return of(null);
        throw error;
      }),
    );
  }

  /** Answers 409 unless the subscription is active. */
  end(subscriptionId: string): Observable<Subscription> {
    return this.http.post<Subscription>(`/api/v1/subscriptions/${subscriptionId}/end`, null);
  }
}
