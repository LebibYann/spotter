import { computed, Injectable, signal } from '@angular/core';

export type Role = 'COACH' | 'ATHLETE' | 'ADMIN';

export interface SessionUser {
  id: string;
  role: Role;
  expiresAt: Date;
}

const STORAGE_KEY = 'spotter.token';
/** Set while the user is a demo account, which has no password and signs in again with one click (D39). */
const DEMO_KEY = 'spotter.demo';

/**
 * Holds the API's access token. It lives in sessionStorage, so it ends with the tab. The token is
 * decoded only to route by role; the API verifies it on every request.
 */
@Injectable({ providedIn: 'root' })
export class Session {
  private readonly token = signal<string | null>(read(STORAGE_KEY));
  private readonly signedInAsDemo = signal(read(DEMO_KEY) !== null);

  readonly user = computed(() => decode(this.token()));
  readonly demo = this.signedInAsDemo.asReadonly();

  accessToken(): string | null {
    const user = this.user();
    return user && user.expiresAt > new Date() ? this.token() : null;
  }

  start(token: string, { demo }: { demo: boolean } = { demo: false }): void {
    sessionStorage.setItem(STORAGE_KEY, token);
    if (demo) sessionStorage.setItem(DEMO_KEY, 'true');
    else sessionStorage.removeItem(DEMO_KEY);
    this.token.set(token);
    this.signedInAsDemo.set(demo);
  }

  end(): void {
    sessionStorage.removeItem(STORAGE_KEY);
    sessionStorage.removeItem(DEMO_KEY);
    this.token.set(null);
    this.signedInAsDemo.set(false);
  }
}

function read(key: string): string | null {
  try {
    return sessionStorage.getItem(key);
  } catch {
    return null;
  }
}

function decode(token: string | null): SessionUser | null {
  const payload = token?.split('.')[1];
  if (!payload) return null;
  try {
    const claims = JSON.parse(atob(payload.replace(/-/g, '+').replace(/_/g, '/'))) as {
      sub: string;
      role: Role;
      exp: number;
    };
    return { id: claims.sub, role: claims.role, expiresAt: new Date(claims.exp * 1000) };
  } catch {
    return null;
  }
}
