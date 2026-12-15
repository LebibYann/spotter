import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';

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
}
