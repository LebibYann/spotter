import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { Session } from '../../core/auth/session';
import { fakeToken } from '../../core/auth/test-tokens';
import { UserMenu } from './user-menu';

const ATHLETE_ID = 'a1000000-0000-4000-8000-000000000001';

describe('UserMenu', () => {
  let fixture: ComponentFixture<UserMenu>;
  let http: HttpTestingController;
  let session: Session;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([{ path: '**', children: [] }]),
        provideHttpClient(),
        provideHttpClientTesting(),
      ],
    });
    http = TestBed.inject(HttpTestingController);
    session = TestBed.inject(Session);
  });

  afterEach(() => {
    session.end();
    localStorage.clear();
    document
      .querySelectorAll('.cdk-overlay-container')
      .forEach((overlay) => (overlay.innerHTML = ''));
  });

  async function signIn(
    role: 'COACH' | 'ATHLETE',
    { demo = false, name = 'Jordan Vale' as string | null } = {},
  ): Promise<void> {
    session.start(fakeToken(role, 900, ATHLETE_ID), { demo });
    fixture = TestBed.createComponent(UserMenu);
    fixture.detectChanges();
    const request = http.expectOne('/api/v1/me');
    if (name) request.flush({ id: ATHLETE_ID, role, name });
    else request.flush(null, { status: 500, statusText: 'Server Error' });
    await fixture.whenStable();
    fixture.detectChanges();
  }

  const trigger = () => (fixture.nativeElement as HTMLElement).querySelector('button')!;
  const panel = () => document.querySelector<HTMLElement>('[role="menu"]');
  const items = () => Array.from(document.querySelectorAll<HTMLElement>('[role="menuitem"]'));

  async function settle(): Promise<void> {
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
  }

  /** What the browser does when a button has focus and Enter is pressed: a keydown, then a click. */
  function pressEnter(element: HTMLElement): void {
    element.dispatchEvent(
      new KeyboardEvent('keydown', { key: 'Enter', keyCode: 13, bubbles: true }),
    );
    element.click();
  }

  function pressEscape(element: HTMLElement): void {
    element.dispatchEvent(
      new KeyboardEvent('keydown', { key: 'Escape', keyCode: 27, bubbles: true }),
    );
  }

  it('names the user and the role on its button', async () => {
    await signIn('COACH');

    expect(trigger().getAttribute('aria-label')).toBe('Jordan Vale, Coach');
    expect(trigger().textContent).toContain('Jordan Vale');
    expect(trigger().textContent).toContain('Coach');
  });

  it('shows the name, the role and Sign out in the menu, and no demo label for a real account', async () => {
    await signIn('ATHLETE', { name: 'Sam Okafor' });

    trigger().click();
    await settle();

    const text = panel()!.textContent!;
    expect(text).toContain('Sam Okafor');
    expect(text).toContain('Athlete');
    expect(text).not.toContain('Demo account');
    expect(items().map((item) => item.textContent?.trim())).toEqual(['Sign out']);
  });

  it('labels a demo account in the menu and on the button', async () => {
    await signIn('COACH', { demo: true });

    expect(trigger().getAttribute('aria-label')).toBe('Jordan Vale, Coach, demo account');
    trigger().click();
    await settle();

    expect(panel()!.textContent).toContain('Demo account');
  });

  it('falls back to the role alone when the name does not load', async () => {
    await signIn('ATHLETE', { name: null });

    expect(trigger().getAttribute('aria-label')).toBe('Athlete');
    trigger().click();
    await settle();

    expect(panel()!.textContent).toContain('Athlete');
  });

  it('works from the keyboard: Enter opens it onto Sign out, Escape closes it back onto the button', async () => {
    await signIn('COACH');
    trigger().focus();

    pressEnter(trigger());
    await settle();

    expect(trigger().getAttribute('aria-expanded')).toBe('true');
    expect(document.activeElement).toBe(items()[0]);

    pressEscape(document.activeElement as HTMLElement);
    await settle();

    // The panel leaves after an exit animation, which jsdom never finishes: the button says it is closed.
    expect(trigger().getAttribute('aria-expanded')).toBe('false');
    expect(document.activeElement).toBe(trigger());
  });

  it('signs out from the keyboard: revokes the cookie, forgets the unsaved sets and goes to sign in', async () => {
    const other = 'a1000000-0000-4000-8000-000000000002';
    localStorage.setItem(`spotter.draft.${ATHLETE_ID}.s1.1`, '[]');
    localStorage.setItem(`spotter.draft.${other}.s1.1`, '[]');
    await signIn('ATHLETE');
    trigger().focus();
    pressEnter(trigger());
    await settle();

    pressEnter(document.activeElement as HTMLElement);
    await fixture.whenStable();

    expect(session.user()).toBeNull();
    http.expectOne({ method: 'POST', url: '/api/v1/auth/sign-out' }).flush(null);
    expect(TestBed.inject(Router).url).toBe('/sign-in');
    expect(localStorage.getItem(`spotter.draft.${ATHLETE_ID}.s1.1`)).toBeNull();
    expect(localStorage.getItem(`spotter.draft.${other}.s1.1`)).not.toBeNull();
  });

  it('shows nothing to a visitor', () => {
    fixture = TestBed.createComponent(UserMenu);
    fixture.detectChanges();

    expect((fixture.nativeElement as HTMLElement).querySelector('button')).toBeNull();
    http.expectNone('/api/v1/me');
  });
});
