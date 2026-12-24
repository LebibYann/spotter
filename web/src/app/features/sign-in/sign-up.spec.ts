import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { Role, Session } from '../../core/auth/session';
import { fakeToken } from '../../core/auth/test-tokens';
import { SignUp } from './sign-up';

describe('SignUp', () => {
  let http: HttpTestingController;
  let fixture: ComponentFixture<SignUp>;
  let page: HTMLElement;
  let navigate: ReturnType<typeof vi.spyOn>;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [SignUp],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    });
    http = TestBed.inject(HttpTestingController);
    navigate = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
    fixture = TestBed.createComponent(SignUp);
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

  const roleCards = () => Array.from(page.querySelectorAll('.role-choice'));

  async function choose(role: 'Coach' | 'Athlete'): Promise<void> {
    const card = roleCards().find((c) => c.querySelector('.role-name')?.textContent?.trim() === role);
    card!.querySelector('input')!.click();
    await settle();
  }

  const submitButton = () => page.querySelector<HTMLButtonElement>('button[type=submit]')!;
  async function submit(): Promise<void> {
    submitButton().click();
    await settle();
  }

  async function fillIdentity(): Promise<void> {
    await fill('Name', 'Jordan Vale');
    await fill('Email', 'jordan@example.test');
    await fill('Password', 'correct horse battery');
  }

  const fieldMessages = () => Array.from(page.querySelectorAll('mat-error')).map((e) => e.textContent?.trim());
  const failure = () => page.querySelector('[role=alert]')?.textContent?.trim();

  it.each<['Coach' | 'Athlete', string, Role, string]>([
    ['Coach', '/api/v1/auth/coaches', 'COACH', '/coach'],
    ['Athlete', '/api/v1/auth/athletes', 'ATHLETE', '/athlete'],
  ])('signs a %s up through %s and goes home', async (choice, url, role, home) => {
    const token = fakeToken(role);
    await choose(choice);
    await fillIdentity();
    await submit();

    const post = http.expectOne({ method: 'POST', url });
    expect(post.request.body).toEqual({
      name: 'Jordan Vale',
      email: 'jordan@example.test',
      password: 'correct horse battery',
    });
    post.flush({ token }, { status: 201, statusText: 'Created' });
    await settle();

    expect(TestBed.inject(Session).accessToken()).toBe(token);
    expect(navigate).toHaveBeenCalledWith(home);
  });

  it('offers two roles, each explaining itself, and nobody is preselected', () => {
    expect(roleCards().map((c) => c.querySelector('.role-name')!.textContent!.trim())).toEqual(['Coach', 'Athlete']);
    expect(roleCards()[0].textContent).toContain('I write programs.');
    expect(roleCards()[1].textContent).toContain('I follow a plan.');
    expect(page.querySelectorAll<HTMLInputElement>('.role-choice input:checked').length).toBe(0);
  });

  it('says what is missing when no role is chosen, and sends nothing', async () => {
    await fillIdentity();
    expect(submitButton().disabled).toBe(false);

    await submit();

    expect(failure()).toBe('Choose coach or athlete to create your account.');
    expect(page.querySelector('fieldset')!.getAttribute('aria-describedby')).toBe('role-missing');
  });

  it('stops saying so once a role is chosen, and then creates the account', async () => {
    await fillIdentity();
    await submit();
    await choose('Athlete');

    expect(failure()).toBeUndefined();

    await submit();
    http.expectOne('/api/v1/auth/athletes').flush({ token: fakeToken('ATHLETE') }, { status: 201, statusText: 'Created' });
    await settle();
    expect(navigate).toHaveBeenCalledWith('/athlete');
  });

  it('marks the fields the API rejects with its messages', async () => {
    await choose('Coach');
    await submit();
    http.expectOne('/api/v1/auth/coaches').flush(
      {
        status: 400,
        errors: [
          { field: 'name', message: 'must not be blank' },
          { field: 'email', message: 'must be a well-formed email address' },
          { field: 'password', message: 'size must be between 12 and 2147483647' },
        ],
      },
      { status: 400, statusText: 'Bad Request' },
    );
    await settle();

    expect(fieldMessages()).toEqual([
      'must not be blank',
      'must be a well-formed email address',
      'size must be between 12 and 2147483647',
    ]);
    expect(failure()).toBeUndefined();
    expect(TestBed.inject(Session).user()).toBeNull();
  });

  it('puts a taken email under the email field', async () => {
    await choose('Athlete');
    await fillIdentity();
    await submit();
    http
      .expectOne('/api/v1/auth/athletes')
      .flush({ status: 409, detail: 'An account already uses this email.' }, { status: 409, statusText: 'Conflict' });
    await settle();

    expect(fieldMessages()).toEqual(['An account already uses this email.']);
    expect(failure()).toBeUndefined();
    expect(navigate).not.toHaveBeenCalled();
  });

  it('says so when the API fails, and lets the user try again', async () => {
    await choose('Coach');
    await submit();
    http.expectOne('/api/v1/auth/coaches').flush(null, { status: 500, statusText: 'Server Error' });
    await settle();

    expect(failure()).toBe('The account was not created. Try again.');
    expect(submitButton().disabled).toBe(false);
  });
});
