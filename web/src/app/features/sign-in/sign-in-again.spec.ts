import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { MATERIAL_ANIMATIONS } from '@angular/material/core';
import { provideRouter, Router } from '@angular/router';
import { authInterceptor } from '../../core/auth/auth.interceptor';
import { Reauthentication } from '../../core/auth/reauthentication';
import { Role, Session } from '../../core/auth/session';
import { fakeToken } from '../../core/auth/test-tokens';
import { SignInAgain } from './sign-in-again';

const ME = 'a1000000-0000-4000-8000-000000000001';
const SOMEONE_ELSE = 'a1000000-0000-4000-8000-000000000002';
const SAVE_URL = '/api/v1/athlete/sessions/s1/log';
const unauthorized = { status: 401, statusText: 'Unauthorized' };

describe('Signing in again after the token expired', () => {
  let http: HttpTestingController;
  let navigate: ReturnType<typeof vi.spyOn>;
  let saved: unknown;
  let failure: unknown;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([authInterceptor])),
        provideHttpClientTesting(),
        provideRouter([]),
        { provide: Reauthentication, useClass: SignInAgain },
        // The dialog closes once its animation ends, which jsdom never plays.
        { provide: MATERIAL_ANIMATIONS, useValue: { animationsDisabled: true } },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    navigate = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
  });

  afterEach(() => {
    http.verify();
    TestBed.inject(Session).end();
    document.querySelectorAll('.cdk-overlay-container').forEach((overlay) => overlay.remove());
  });

  function expiredAs(role: Role, { demo }: { demo: boolean } = { demo: false }): void {
    TestBed.inject(Session).start(fakeToken(role, -60, ME), { demo });
  }

  /** Sends a save that the API refuses: its token has expired. */
  async function saveRefused(): Promise<void> {
    saved = undefined;
    failure = undefined;
    TestBed.inject(HttpClient)
      .post(SAVE_URL, { sets: [] })
      .subscribe({ next: (body) => (saved = body), error: (error: unknown) => (failure = error) });
    http.expectOne(SAVE_URL).flush(null, unauthorized);
    // The refresh cookie is gone too (D43), so the user signs in again.
    http.expectOne('/api/v1/auth/refresh').flush(null, unauthorized);
    await settle();
  }

  async function settle(): Promise<void> {
    TestBed.tick();
    await new Promise((resolve) => setTimeout(resolve, 0));
    TestBed.tick();
  }

  const dialog = () => document.querySelector<HTMLElement>('app-sign-in-again');
  const button = (text: string) =>
    [...dialog()!.querySelectorAll('button')].find((b) => b.textContent!.trim().startsWith(text))!;

  async function signInWithPassword(): Promise<void> {
    const fill = (type: string, text: string) => {
      const field = dialog()!.querySelector<HTMLInputElement>(`input[type=${type}]`)!;
      field.value = text;
      field.dispatchEvent(new Event('input'));
    };
    fill('email', 'athlete@example.test');
    fill('password', 'correct horse');
    dialog()!.querySelector('form')!.dispatchEvent(new Event('submit'));
    await settle();
  }

  it('opens over the page, and once the same athlete signs in, sends the save once more', async () => {
    expiredAs('ATHLETE');
    await saveRefused();
    expect(dialog()).not.toBeNull();

    await signInWithPassword();
    const signIn = http.expectOne('/api/v1/auth/sign-in');
    expect(signIn.request.body).toEqual({
      email: 'athlete@example.test',
      password: 'correct horse',
    });
    const token = fakeToken('ATHLETE', 900, ME);
    signIn.flush({ token });
    await settle();

    const retried = http.expectOne(SAVE_URL);
    expect(retried.request.headers.get('Authorization')).toBe(`Bearer ${token}`);
    retried.flush({ logged: true }, { status: 201, statusText: 'Created' });
    expect(saved).toEqual({ logged: true });
    expect(failure).toBeUndefined();
    expect(navigate).not.toHaveBeenCalled();
    expect(dialog()).toBeNull();
  });

  it('says the password is wrong and stays open', async () => {
    expiredAs('ATHLETE');
    await saveRefused();

    await signInWithPassword();
    http.expectOne('/api/v1/auth/sign-in').flush(null, unauthorized);
    await settle();

    expect(dialog()!.querySelector('[role=alert]')!.textContent).toContain(
      'The email or the password is wrong.',
    );
    expect(saved).toBeUndefined();
    expect(failure).toBeUndefined();
  });

  it('leaves the page for the home of another account, without resending the save', async () => {
    expiredAs('ATHLETE');
    await saveRefused();

    await signInWithPassword();
    http.expectOne('/api/v1/auth/sign-in').flush({ token: fakeToken('COACH', 900, SOMEONE_ELSE) });
    await settle();

    http.expectNone(SAVE_URL);
    expect(navigate).toHaveBeenCalledWith('/coach');
    expect(failure).toBeDefined();
  });

  it('gives a demo account a one-click button, as it has no password', async () => {
    expiredAs('ATHLETE', { demo: true });
    await saveRefused();

    expect(dialog()!.querySelector('input[type=password]')).toBeNull();
    button('Continue as the demo athlete').click();
    await settle();
    http
      .expectOne({ method: 'POST', url: '/api/v1/auth/demo/athlete' })
      .flush({ token: fakeToken('ATHLETE', 900, ME) });
    await settle();

    http.expectOne(SAVE_URL).flush({ logged: true });
    expect(saved).toEqual({ logged: true });
    expect(TestBed.inject(Session).demo()).toBe(true);
  });

  it('passes the refusal on to the page when the user cancels', async () => {
    expiredAs('ATHLETE');
    await saveRefused();

    button('Cancel').click();
    await settle();

    http.expectNone(SAVE_URL);
    expect(failure).toBeDefined();
    expect(dialog()).toBeNull();
  });

  it('opens one dialog for every request refused at once, and resends each', async () => {
    expiredAs('ATHLETE');
    const client = TestBed.inject(HttpClient);
    const answers: unknown[] = [];
    client.get('/api/v1/a').subscribe((body) => answers.push(body));
    client.get('/api/v1/b').subscribe((body) => answers.push(body));
    http.expectOne('/api/v1/a').flush(null, unauthorized);
    http.expectOne('/api/v1/b').flush(null, unauthorized);
    // One refresh for both, refused: the cookie is gone too.
    http.expectOne('/api/v1/auth/refresh').flush(null, unauthorized);
    await settle();

    expect(document.querySelectorAll('app-sign-in-again')).toHaveLength(1);
    await signInWithPassword();
    http.expectOne('/api/v1/auth/sign-in').flush({ token: fakeToken('ATHLETE', 900, ME) });
    await settle();

    http.expectOne('/api/v1/a').flush('a');
    http.expectOne('/api/v1/b').flush('b');
    expect(answers).toEqual(['a', 'b']);
  });
});
