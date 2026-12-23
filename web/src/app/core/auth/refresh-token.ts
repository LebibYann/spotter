import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { catchError, finalize, map, Observable, of, shareReplay } from 'rxjs';
import { Session, SessionUser } from './session';

const AUTH_URL = '/api/v1/auth';

interface RefreshResponse {
  token: string;
  demo: boolean;
}

/**
 * Trades the refresh cookie for a fresh access token (D43). The cookie is HttpOnly: the browser sends it
 * to the auth routes, and no script of the page ever reads it.
 */
@Injectable({ providedIn: 'root' })
export class RefreshToken {
  private readonly http = inject(HttpClient);
  private readonly session = inject(Session);
  private inFlight: Observable<SessionUser | null> | null = null;

  /**
   * Starts the session again from the cookie. Every caller during one refresh shares its request, so a
   * page that sees several 401s at once rotates the cookie only once.
   *
   * @returns the user now signed in, or null when the cookie is missing, expired or revoked
   */
  refresh(): Observable<SessionUser | null> {
    this.inFlight ??= this.http.post<RefreshResponse>(`${AUTH_URL}/refresh`, null).pipe(
      map(({ token, demo }) => {
        this.session.start(token, { demo });
        return this.session.user();
      }),
      catchError(() => of(null)),
      finalize(() => (this.inFlight = null)),
      shareReplay(1),
    );
    return this.inFlight;
  }

  /** Forgets the session here at once, and asks the API to revoke the cookie's family. */
  signOut(): void {
    this.session.end();
    this.http.post(`${AUTH_URL}/sign-out`, null).subscribe({ error: () => undefined });
  }
}
