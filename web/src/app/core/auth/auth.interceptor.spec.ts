import {
  HttpClient,
  HttpErrorResponse,
  provideHttpClient,
  withInterceptors,
} from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Observable, of } from 'rxjs';
import { authInterceptor } from './auth.interceptor';
import { Reauthentication, ReauthOutcome } from './reauthentication';
import { Session, SessionUser } from './session';
import { fakeToken } from './test-tokens';

const ME = 'b2a7c2f0-0000-4000-8000-000000000001';
const SOMEONE_ELSE = 'b2a7c2f0-0000-4000-8000-000000000002';

/** Stands for the sign-in dialog: whoever it is told to sign in, signs in, with a fresh token. */
class FakeReauthentication extends Reauthentication {
  readonly asked: SessionUser[] = [];
  signsInAs: string | null = ME;

  signInAgain(user: SessionUser): Observable<ReauthOutcome> {
    this.asked.push(user);
    if (this.signsInAs === null) return of('CANCELLED');
    TestBed.inject(Session).start(fakeToken(user.role, 900, this.signsInAs));
    return of(this.signsInAs === user.id ? 'SAME' : 'OTHER');
  }
}

describe('authInterceptor', () => {
  let http: HttpClient;
  let backend: HttpTestingController;
  let reauthentication: FakeReauthentication;

  beforeEach(() => {
    sessionStorage.clear();
    reauthentication = new FakeReauthentication();
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([authInterceptor])),
        provideHttpClientTesting(),
        { provide: Reauthentication, useValue: reauthentication },
      ],
    });
    http = TestBed.inject(HttpClient);
    backend = TestBed.inject(HttpTestingController);
  });

  afterEach(() => backend.verify());

  it('sends the token as a bearer header', () => {
    const token = fakeToken('COACH');
    TestBed.inject(Session).start(token);

    http.get('/api/v1/me').subscribe();

    expect(backend.expectOne('/api/v1/me').request.headers.get('Authorization')).toBe(
      `Bearer ${token}`,
    );
  });

  it('sends no header when signed out', () => {
    http.get('/api/v1/me').subscribe();

    expect(backend.expectOne('/api/v1/me').request.headers.has('Authorization')).toBe(false);
  });

  it('sends no header once the token has expired', () => {
    TestBed.inject(Session).start(fakeToken('COACH', -60));

    http.get('/api/v1/me').subscribe();

    expect(backend.expectOne('/api/v1/me').request.headers.has('Authorization')).toBe(false);
  });

  it('sends the token to the API only', () => {
    TestBed.inject(Session).start(fakeToken('COACH'));

    http.get('https://elsewhere.example/api/v1/me').subscribe();

    expect(
      backend.expectOne('https://elsewhere.example/api/v1/me').request.headers.has('Authorization'),
    ).toBe(false);
  });

  describe('when the API refuses the token (401)', () => {
    const unauthorized = { status: 401, statusText: 'Unauthorized' };
    let body: unknown;
    let failure: unknown;

    function get(url = '/api/v1/me'): void {
      body = undefined;
      failure = undefined;
      http
        .get(url)
        .subscribe({
          next: (value) => (body = value),
          error: (error: unknown) => (failure = error),
        });
    }

    beforeEach(() => TestBed.inject(Session).start(fakeToken('ATHLETE', -60, ME)));

    it('asks the same user to sign in again, then sends the request once more with the new token', () => {
      get();
      backend.expectOne('/api/v1/me').flush(null, unauthorized);

      expect(reauthentication.asked.map((user) => user.id)).toEqual([ME]);
      const retried = backend.expectOne('/api/v1/me');
      expect(retried.request.headers.get('Authorization')).toBe(
        `Bearer ${TestBed.inject(Session).accessToken()}`,
      );
      retried.flush({ id: ME });
      expect(body).toEqual({ id: ME });
      expect(failure).toBeUndefined();
    });

    it('does not resend the request when another account signs in', () => {
      reauthentication.signsInAs = SOMEONE_ELSE;

      get();
      backend.expectOne('/api/v1/me').flush(null, unauthorized);

      backend.expectNone('/api/v1/me');
      expect((failure as HttpErrorResponse).status).toBe(401);
    });

    it('passes the 401 on when nobody signs in', () => {
      reauthentication.signsInAs = null;

      get();
      backend.expectOne('/api/v1/me').flush(null, unauthorized);

      backend.expectNone('/api/v1/me');
      expect((failure as HttpErrorResponse).status).toBe(401);
    });

    it('asks only once: a second 401 is passed on', () => {
      get();
      backend.expectOne('/api/v1/me').flush(null, unauthorized);
      backend.expectOne('/api/v1/me').flush(null, unauthorized);

      expect(reauthentication.asked).toHaveLength(1);
      expect((failure as HttpErrorResponse).status).toBe(401);
    });

    it('leaves a refused sign-in to the sign-in page: wrong credentials are not an expired token', () => {
      get('/api/v1/auth/sign-in');
      backend.expectOne('/api/v1/auth/sign-in').flush(null, unauthorized);

      expect(reauthentication.asked).toHaveLength(0);
      expect((failure as HttpErrorResponse).status).toBe(401);
    });

    it('passes the 401 on when nobody was signed in', () => {
      TestBed.inject(Session).end();

      get();
      backend.expectOne('/api/v1/me').flush(null, unauthorized);

      expect(reauthentication.asked).toHaveLength(0);
      expect((failure as HttpErrorResponse).status).toBe(401);
    });
  });
});
