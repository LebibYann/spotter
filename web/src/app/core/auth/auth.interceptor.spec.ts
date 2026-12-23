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
const REFRESH = '/api/v1/auth/refresh';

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

  afterEach(() => {
    backend.verify();
    TestBed.inject(Session).end();
  });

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

  it('sends no bearer token to the auth routes, so a stale one cannot block a refresh', () => {
    TestBed.inject(Session).start(fakeToken('COACH'));

    http.post('/api/v1/auth/refresh', null).subscribe();

    expect(backend.expectOne('/api/v1/auth/refresh').request.headers.has('Authorization')).toBe(false);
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

    /** The refresh cookie earns a fresh access token for this account. */
    function refreshAs(id: string, demo = false): void {
      const refresh = backend.expectOne(REFRESH);
      expect(refresh.request.method).toBe('POST');
      refresh.flush({ token: fakeToken('ATHLETE', 900, id), demo });
    }

    /** The refresh cookie is missing, expired or revoked. */
    function refreshRefused(): void {
      backend.expectOne(REFRESH).flush(null, unauthorized);
    }

    it('refreshes silently, then sends the request once more with the new token', () => {
      get();
      backend.expectOne('/api/v1/me').flush(null, unauthorized);
      refreshAs(ME);

      const retried = backend.expectOne('/api/v1/me');
      expect(retried.request.headers.get('Authorization')).toBe(
        `Bearer ${TestBed.inject(Session).accessToken()}`,
      );
      retried.flush({ id: ME });
      expect(body).toEqual({ id: ME });
      expect(reauthentication.asked).toHaveLength(0);
    });

    it('shares one refresh between requests refused at once', () => {
      get('/api/v1/me');
      get('/api/v1/athlete/plan');
      backend.expectOne('/api/v1/me').flush(null, unauthorized);
      backend.expectOne('/api/v1/athlete/plan').flush(null, unauthorized);

      refreshAs(ME);

      backend.expectOne('/api/v1/me').flush({});
      backend.expectOne('/api/v1/athlete/plan').flush({});
      expect(reauthentication.asked).toHaveLength(0);
    });

    it('resends without refreshing again when a refresh already replaced the refused token', () => {
      get('/api/v1/me');
      get('/api/v1/athlete/plan');
      backend.expectOne('/api/v1/me').flush(null, unauthorized);
      refreshAs(ME);
      backend.expectOne('/api/v1/me').flush({});

      backend.expectOne('/api/v1/athlete/plan').flush(null, unauthorized);

      backend.expectNone(REFRESH);
      backend.expectOne('/api/v1/athlete/plan').flush({});
      expect(reauthentication.asked).toHaveLength(0);
    });

    it('keeps the demo flag the refresh reports', () => {
      get();
      backend.expectOne('/api/v1/me').flush(null, unauthorized);
      refreshAs(ME, true);
      backend.expectOne('/api/v1/me').flush({});

      expect(TestBed.inject(Session).demo()).toBe(true);
    });

    it('asks the user to sign in again when the refresh names another account', () => {
      get();
      backend.expectOne('/api/v1/me').flush(null, unauthorized);
      refreshAs(SOMEONE_ELSE);

      expect(reauthentication.asked.map((user) => user.id)).toEqual([ME]);
      backend.expectOne('/api/v1/me').flush({});
    });

    it('asks the same user to sign in again when the refresh is refused, then sends the request once more', () => {
      get();
      backend.expectOne('/api/v1/me').flush(null, unauthorized);
      refreshRefused();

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
      refreshRefused();

      backend.expectNone('/api/v1/me');
      expect((failure as HttpErrorResponse).status).toBe(401);
    });

    it('passes the 401 on when nobody signs in', () => {
      reauthentication.signsInAs = null;

      get();
      backend.expectOne('/api/v1/me').flush(null, unauthorized);
      refreshRefused();

      backend.expectNone('/api/v1/me');
      expect((failure as HttpErrorResponse).status).toBe(401);
    });

    it('asks only once: a second 401 is passed on', () => {
      get();
      backend.expectOne('/api/v1/me').flush(null, unauthorized);
      refreshRefused();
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

      backend.expectNone(REFRESH);
      expect(reauthentication.asked).toHaveLength(0);
      expect((failure as HttpErrorResponse).status).toBe(401);
    });
  });
});
