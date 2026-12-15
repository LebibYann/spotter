import { HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { Session } from './session';

/** Sends the session's token with every API request. */
export const authInterceptor: HttpInterceptorFn = (request, next) => {
  const token = inject(Session).accessToken();
  return next(token ? request.clone({ setHeaders: { Authorization: `Bearer ${token}` } }) : request);
};
