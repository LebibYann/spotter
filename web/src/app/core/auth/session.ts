import { computed, Injectable, signal } from '@angular/core';

export type Role = 'COACH' | 'ATHLETE' | 'ADMIN';

export interface SessionUser {
  id: string;
  role: Role;
  expiresAt: Date;
}

const STORAGE_KEY = 'spotter.token';

/**
 * Holds the API's access token. It lives in sessionStorage, so it ends with the tab. The token is
 * decoded only to route by role; the API verifies it on every request.
 */
@Injectable({ providedIn: 'root' })
export class Session {
  private readonly token = signal<string | null>(readStoredToken());

  readonly user = computed(() => decode(this.token()));

  accessToken(): string | null {
    const user = this.user();
    return user && user.expiresAt > new Date() ? this.token() : null;
  }

  start(token: string): void {
    sessionStorage.setItem(STORAGE_KEY, token);
    this.token.set(token);
  }

  end(): void {
    sessionStorage.removeItem(STORAGE_KEY);
    this.token.set(null);
  }
}

function readStoredToken(): string | null {
  try {
    return sessionStorage.getItem(STORAGE_KEY);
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
