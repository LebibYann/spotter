import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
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
});
