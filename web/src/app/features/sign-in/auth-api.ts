import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { catchError, map, Observable, of } from 'rxjs';

export type SignUpRole = 'COACH' | 'ATHLETE';

export interface Credentials {
  email: string;
  password: string;
}

export interface SignUpDraft extends Credentials {
  name: string;
}

export interface TokenResponse {
  token: string;
}

const AUTH_URL = '/api/v1/auth';
const SIGN_UP_PATHS: Record<SignUpRole, string> = { COACH: 'coaches', ATHLETE: 'athletes' };
const DEMO_PATHS: Record<SignUpRole, string> = { COACH: 'coach', ATHLETE: 'athlete' };

/** The API's public routes: the caller has no token yet. */
@Injectable({ providedIn: 'root' })
export class AuthApi {
  private readonly http = inject(HttpClient);

  signIn(credentials: Credentials): Observable<TokenResponse> {
    return this.http.post<TokenResponse>(`${AUTH_URL}/sign-in`, credentials);
  }

  signUp(role: SignUpRole, draft: SignUpDraft): Observable<TokenResponse> {
    return this.http.post<TokenResponse>(`${AUTH_URL}/${SIGN_UP_PATHS[role]}`, draft);
  }

  /** True only where the demo runs: elsewhere the API has no demo route and answers 404 (D39). */
  demoAvailable(): Observable<boolean> {
    return this.http.get(`${AUTH_URL}/demo`).pipe(
      map(() => true),
      catchError(() => of(false)),
    );
  }

  /** Signs in the seeded demo coach or demo athlete. No password: the demo accounts have none anyone knows. */
  demoSignIn(role: SignUpRole): Observable<TokenResponse> {
    return this.http.post<TokenResponse>(`${AUTH_URL}/demo/${DEMO_PATHS[role]}`, null);
  }
}
