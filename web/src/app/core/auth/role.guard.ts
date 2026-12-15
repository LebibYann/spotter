import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { Role, Session } from './session';

/** Lets a signed-in user with the given role through. Anyone else goes to the sign-in page. */
export function requireRole(role: Role): CanActivateFn {
  return () => {
    const session = inject(Session);
    const allowed = session.accessToken() !== null && session.user()?.role === role;
    return allowed || inject(Router).parseUrl('/sign-in');
  };
}
