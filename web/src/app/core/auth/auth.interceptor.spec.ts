import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { authInterceptor } from './auth.interceptor';
import { Session } from './session';
import { fakeToken } from './test-tokens';

describe('authInterceptor', () => {
  let http: HttpClient;
  let backend: HttpTestingController;

  beforeEach(() => {
    sessionStorage.clear();
    TestBed.configureTestingModule({
      providers: [provideHttpClient(withInterceptors([authInterceptor])), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpClient);
    backend = TestBed.inject(HttpTestingController);
  });

  afterEach(() => backend.verify());

  it('sends the token as a bearer header', () => {
    const token = fakeToken('COACH');
    TestBed.inject(Session).start(token);

    http.get('/api/v1/me').subscribe();

    expect(backend.expectOne('/api/v1/me').request.headers.get('Authorization')).toBe(`Bearer ${token}`);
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
});
