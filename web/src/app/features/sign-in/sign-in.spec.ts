import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting, TestRequest } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { Role, Session } from '../../core/auth/session';
import { fakeToken } from '../../core/auth/test-tokens';
import { SignIn } from './sign-in';

describe('SignIn', () => {
  let http: HttpTestingController;
  let fixture: ComponentFixture<SignIn>;
  let page: HTMLElement;
  let navigate: ReturnType<typeof vi.spyOn>;
  let demoProbe: TestRequest;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [SignIn],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    });
    http = TestBed.inject(HttpTestingController);
    navigate = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
    fixture = TestBed.createComponent(SignIn);
    page = fixture.nativeElement as HTMLElement;
    fixture.detectChanges();
    // The page asks whether the demo runs. Left unanswered, it offers no demo.
    demoProbe = http.expectOne({ method: 'GET', url: '/api/v1/auth/demo' });
  });

  afterEach(() => {
    http.verify();
    TestBed.inject(Session).end();
  });

  async function settle(): Promise<void> {
    await fixture.whenStable();
    fixture.detectChanges();
  }

  async function fill(label: string, text: string): Promise<void> {
    const field = Array.from(page.querySelectorAll('mat-form-field')).find((f) => f.querySelector('mat-label')?.textContent === label);
    const input = field!.querySelector('input')!;
    input.value = text;
    input.dispatchEvent(new Event('input'));
    await settle();
  }

  async function submit(): Promise<void> {
    page.querySelector<HTMLButtonElement>('button[type=submit]')!.click();
    await settle();
  }

  const fieldMessages = () => Array.from(page.querySelectorAll('mat-error')).map((e) => e.textContent?.trim());
  const failure = () => page.querySelector('[role=alert]')?.textContent?.trim();

  it.each<[Role, string]>([
    ['COACH', '/coach'],
    ['ATHLETE', '/athlete'],
    ['ADMIN', '/admin'],
  ])('signs a %s in and goes to %s', async (role, home) => {
    const token = fakeToken(role);
    await fill('Email', 'jordan@example.test');
    await fill('Password', 'correct horse battery');
    await submit();

    const post = http.expectOne({ method: 'POST', url: '/api/v1/auth/sign-in' });
    expect(post.request.body).toEqual({ email: 'jordan@example.test', password: 'correct horse battery' });
    post.flush({ token });
    await settle();

    expect(TestBed.inject(Session).accessToken()).toBe(token);
    expect(navigate).toHaveBeenCalledWith(home);
  });

  it('shows one message for a 401, under no field', async () => {
    await fill('Email', 'jordan@example.test');
    await fill('Password', 'wrong password!');
    await submit();
    http
      .expectOne('/api/v1/auth/sign-in')
      .flush({ status: 401, detail: 'The email or the password is wrong.' }, { status: 401, statusText: 'Unauthorized' });
    await settle();

    expect(failure()).toBe('The email or the password is wrong.');
    expect(fieldMessages()).toEqual([]);
    expect(TestBed.inject(Session).user()).toBeNull();
    expect(navigate).not.toHaveBeenCalled();
  });

  it('marks the fields the API rejects with its messages', async () => {
    await submit();
    http.expectOne('/api/v1/auth/sign-in').flush(
      {
        status: 400,
        errors: [
          { field: 'email', message: 'must not be blank' },
          { field: 'password', message: 'must not be blank' },
        ],
      },
      { status: 400, statusText: 'Bad Request' },
    );
    await settle();

    expect(fieldMessages()).toEqual(['must not be blank', 'must not be blank']);
    expect(failure()).toBeUndefined();
  });

  it('says so when the API fails, and lets the user try again', async () => {
    await submit();
    http.expectOne('/api/v1/auth/sign-in').flush(null, { status: 500, statusText: 'Server Error' });
    await settle();

    expect(failure()).toBe('You were not signed in. Try again.');
    expect(page.querySelector<HTMLButtonElement>('button[type=submit]')!.disabled).toBe(false);
  });

  it('does not send a second request while the first is pending', async () => {
    await submit();
    expect(page.querySelector<HTMLButtonElement>('button[type=submit]')!.disabled).toBe(true);
    await submit();

    http.expectOne('/api/v1/auth/sign-in').flush({ token: fakeToken('COACH') });
  });

  const demoButtons = () =>
    Array.from(page.querySelectorAll<HTMLButtonElement>('.demo button')).map((b) => b.textContent?.trim());

  it('offers no demo where the API has no demo route', async () => {
    demoProbe.flush(null, { status: 404, statusText: 'Not Found' });
    await settle();

    expect(demoButtons()).toEqual([]);
  });

  it.each<[string, string, Role, string]>([
    ['Try as coach', '/api/v1/auth/demo/coach', 'COACH', '/coach'],
    ['Try as athlete', '/api/v1/auth/demo/athlete', 'ATHLETE', '/athlete'],
  ])('where the demo runs, %s signs in with one click', async (label, url, role, home) => {
    demoProbe.flush(null, { status: 204, statusText: 'No Content' });
    await settle();
    expect(demoButtons()).toEqual(['Try as coach', 'Try as athlete']);

    Array.from(page.querySelectorAll<HTMLButtonElement>('.demo button')).find((b) => b.textContent?.trim() === label)!.click();
    await settle();
    const token = fakeToken(role);
    http.expectOne({ method: 'POST', url }).flush({ token });
    await settle();

    expect(TestBed.inject(Session).accessToken()).toBe(token);
    expect(navigate).toHaveBeenCalledWith(home);
  });

  it('puts the demo before the form, and gives each demo action a sentence about what it shows', async () => {
    demoProbe.flush(null, { status: 204, statusText: 'No Content' });
    await settle();

    const demo = page.querySelector('.demo')!;
    const form = page.querySelector('form')!;
    expect(demo.compareDocumentPosition(form) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
    expect(demo.textContent).toContain('Follow three athletes and see who is on track.');
    expect(demo.textContent).toContain("Open today's session");
  });

  it('is only the form where the demo is off', async () => {
    demoProbe.flush(null, { status: 404, statusText: 'Not Found' });
    await settle();

    expect(page.querySelector('.demo')).toBeNull();
    expect(page.textContent).not.toContain('Try as');
    expect(page.querySelector('form')).not.toBeNull();
  });

  it('says so when the demo sign-in fails, and lets the visitor try again', async () => {
    demoProbe.flush(null, { status: 204, statusText: 'No Content' });
    await settle();

    page.querySelector<HTMLButtonElement>('.demo button')!.click();
    await settle();
    http.expectOne('/api/v1/auth/demo/coach').flush(null, { status: 500, statusText: 'Server Error' });
    await settle();

    expect(failure()).toBe('You were not signed in. Try again.');
    expect(page.querySelector<HTMLButtonElement>('.demo button')!.disabled).toBe(false);
    expect(navigate).not.toHaveBeenCalled();
  });
});
