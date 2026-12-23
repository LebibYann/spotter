import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { firstValueFrom } from 'rxjs';
import { authInterceptor } from './auth.interceptor';
import { Reauthentication } from './reauthentication';
import { RefreshToken } from './refresh-token';
import { Session } from './session';
import { fakeToken } from './test-tokens';

const ME = 'b2a7c2f0-0000-4000-8000-000000000001';
const unauthorized = { status: 401, statusText: 'Unauthorized' };

describe('RefreshToken', () => {
  let backend: HttpTestingController;
  let refreshToken: RefreshToken;
  let session: Session;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([authInterceptor])),
        provideHttpClientTesting(),
        { provide: Reauthentication, useValue: {} },
      ],
    });
    backend = TestBed.inject(HttpTestingController);
    refreshToken = TestBed.inject(RefreshToken);
    session = TestBed.inject(Session);
  });

  afterEach(() => {
    backend.verify();
    session.end();
  });

  it('restores the session of a new tab or a reload from the refresh cookie', async () => {
    const restored = firstValueFrom(refreshToken.refresh());

    backend.expectOne('/api/v1/auth/refresh').flush({ token: fakeToken('COACH', 900, ME), demo: false });

    expect((await restored)?.id).toBe(ME);
    expect(session.user()).toMatchObject({ id: ME, role: 'COACH' });
  });

  it('stays signed out when the cookie is missing or refused', async () => {
    const restored = firstValueFrom(refreshToken.refresh());

    backend.expectOne('/api/v1/auth/refresh').flush(null, unauthorized);

    expect(await restored).toBeNull();
    expect(session.user()).toBeNull();
  });

  it('starts a new refresh once the last one is over', () => {
    refreshToken.refresh().subscribe();
    backend.expectOne('/api/v1/auth/refresh').flush({ token: fakeToken('COACH'), demo: false });

    refreshToken.refresh().subscribe();

    backend.expectOne('/api/v1/auth/refresh').flush({ token: fakeToken('COACH'), demo: false });
  });

  it('revokes the refresh cookie on sign-out, and forgets the session at once', () => {
    session.start(fakeToken('COACH'));

    refreshToken.signOut();

    expect(session.user()).toBeNull();
    const signOut = backend.expectOne('/api/v1/auth/sign-out');
    expect(signOut.request.method).toBe('POST');
    signOut.flush(null, { status: 204, statusText: 'No Content' });
  });
});
