import { HttpErrorResponse, HttpInterceptorFn, HttpRequest } from '@angular/common/http';
import { inject } from '@angular/core';
import { catchError, map, Observable, of, switchMap, throwError } from 'rxjs';
import { Reauthentication } from './reauthentication';
import { RefreshToken } from './refresh-token';
import { Session, SessionUser } from './session';

/** The API's own routes. The token goes nowhere else. */
const API = '/api/';
/**
 * The auth routes take no bearer token: they run on the refresh cookie or on credentials. Their 401
 * means wrong credentials or a dead cookie, which signing in again from here cannot fix.
 */
const AUTH = '/api/v1/auth/';

/**
 * Sends the session's token with every API request. When the API refuses it (401), refreshes it
 * silently from the cookie and sends the request once more (D43). Only when that fails does it ask the
 * same user to sign in again over the page, so the page keeps its state either way.
 */
export const authInterceptor: HttpInterceptorFn = (request, next) => {
  if (!request.url.startsWith(API)) return next(request);
  if (request.url.startsWith(AUTH)) return next(request);
  const session = inject(Session);
  const refreshToken = inject(RefreshToken);
  const reauthentication = inject(Reauthentication);
  const sent = session.accessToken();
  const withToken = (outgoing: HttpRequest<unknown>) => {
    const token = session.accessToken();
    return token ? outgoing.clone({ setHeaders: { Authorization: `Bearer ${token}` } }) : outgoing;
  };
  const signInAgain = (user: SessionUser, error: unknown) =>
    reauthentication
      .signInAgain(user)
      .pipe(
        switchMap((outcome) =>
          outcome === 'SAME' ? next(withToken(request)) : throwError(() => error),
        ),
      );
  const refreshed = (user: SessionUser): Observable<boolean> => {
    // Another request's refresh already replaced the refused token: no need to rotate the cookie again.
    const current = session.accessToken();
    if (current && current !== sent && session.user()?.id === user.id) {
      return of(true);
    }
    return refreshToken.refresh().pipe(map((now) => now?.id === user.id));
  };

  return next(withToken(request)).pipe(
    catchError((error: unknown) => {
      const user = session.user();
      if (!(error instanceof HttpErrorResponse) || error.status !== 401 || !user) {
        return throwError(() => error);
      }
      return refreshed(user).pipe(
        switchMap((same) => (same ? next(withToken(request)) : signInAgain(user, error))),
      );
    }),
  );
};
