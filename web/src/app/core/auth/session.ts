import { computed, Injectable, signal } from '@angular/core';

export type Role = 'COACH' | 'ATHLETE' | 'ADMIN';

export interface SessionUser {
  id: string;
  role: Role;
  expiresAt: Date;
}

/**
 * Holds the API's access token, in memory only (D43): a reload or a new tab starts signed out, and
 * `RefreshToken` restores the session from the refresh cookie. The token is decoded only to route by
 * role; the API verifies it on every request.
 */
@Injectable({ providedIn: 'root' })
export class Session {
  private readonly token = signal<string | null>(null);
  /** Set while the user is a demo account, which has no password and signs in again with one click (D39). */
  private readonly signedInAsDemo = signal(false);

  readonly user = computed(() => decode(this.token()));
  readonly demo = this.signedInAsDemo.asReadonly();

  accessToken(): string | null {
    const user = this.user();
    return user && user.expiresAt > new Date() ? this.token() : null;
  }

  start(token: string, { demo }: { demo: boolean } = { demo: false }): void {
    this.token.set(token);
    this.signedInAsDemo.set(demo);
  }

  end(): void {
    this.token.set(null);
    this.signedInAsDemo.set(false);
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
