import { Role, SessionUser } from '../../core/auth/session';

const ROLE_HOMES: Record<Role, string> = {
  COACH: '/coach',
  ATHLETE: '/athlete',
  ADMIN: '/admin',
};

/** Where a user lands after signing in or up. A token the front end cannot read lands on the home page. */
export function homeFor(user: SessionUser | null): string {
  return user ? ROLE_HOMES[user.role] : '/';
}
