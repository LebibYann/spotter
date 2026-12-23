import { HttpErrorResponse, HttpInterceptorFn, HttpRequest } from '@angular/common/http';
import { inject } from '@angular/core';
import { catchError, switchMap, throwError } from 'rxjs';
import { Reauthentication } from './reauthentication';
import { Session } from './session';

/** The API's own routes. The token goes nowhere else. */
const API = '/api/';
/** The sign-in routes answer 401 for wrong credentials, which signing in again cannot fix. */
const AUTH = '/api/v1/auth/';

/**
 * Sends the session's token with every API request. When the API refuses it (401), asks the same user
 * to sign in again over the page, then sends the request once more, so the page keeps its state.
 */
export const authInterceptor: HttpInterceptorFn = (request, next) => {
  if (!request.url.startsWith(API)) return next(request);
  const session = inject(Session);
  const reauthentication = inject(Reauthentication);
  const withToken = (outgoing: HttpRequest<unknown>) => {
    const token = session.accessToken();
    return token ? outgoing.clone({ setHeaders: { Authorization: `Bearer ${token}` } }) : outgoing;
  };

  return next(withToken(request)).pipe(
    catchError((error: unknown) => {
      const user = session.user();
      if (
        !(error instanceof HttpErrorResponse) ||
        error.status !== 401 ||
        request.url.startsWith(AUTH) ||
        !user
      ) {
        return throwError(() => error);
      }
      return reauthentication
        .signInAgain(user)
        .pipe(
          switchMap((outcome) =>
            outcome === 'SAME' ? next(withToken(request)) : throwError(() => error),
          ),
        );
    }),
  );
};
