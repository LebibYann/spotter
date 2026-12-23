import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { Session } from '../../core/auth/session';
import { fakeToken } from '../../core/auth/test-tokens';
import { CoachShell } from './coach-shell';
import { PendingRequests } from './pending-requests';

@Component({ template: '<h1>A page</h1>' })
class Page {}

describe('CoachShell', () => {
  let http: HttpTestingController;
  let harness: RouterTestingHarness;
  let page: HTMLElement;

  beforeEach(async () => {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([
          {
            path: 'coach',
            component: CoachShell,
            children: [
              { path: 'athletes', component: Page },
              { path: 'athletes/:id', component: Page },
              { path: 'programs', component: Page },
              { path: 'exercises', component: Page },
              { path: 'settings', component: Page },
            ],
          },
        ]),
        provideHttpClient(),
        provideHttpClientTesting(),
      ],
    });
    TestBed.inject(Session).start(fakeToken('COACH'));
    http = TestBed.inject(HttpTestingController);
    harness = await RouterTestingHarness.create();
  });

  afterEach(() => TestBed.inject(Session).end());

  async function open(url: string, pending: number): Promise<void> {
    await harness.navigateByUrl(url);
    http
      .expectOne('/api/v1/coach/subscriptions?status=PENDING')
      .flush(Array.from({ length: pending }, () => ({})));
    http.expectOne('/api/v1/me').flush({ id: 'x', role: 'COACH', name: 'Jordan Vale' });
    await harness.fixture.whenStable();
    harness.detectChanges();
    page = harness.fixture.nativeElement as HTMLElement;
  }

  const nav = () => page.querySelector<HTMLElement>('nav[aria-label="Main"]')!;
  const links = () => Array.from(nav().querySelectorAll('a'));
  const current = () => links().filter((a) => a.getAttribute('aria-current') === 'page');

  it('offers Athletes, Programs, Exercises and Settings, in that order', async () => {
    await open('/coach/athletes', 0);

    expect(links().map((a) => a.querySelector('.label')!.textContent)).toEqual([
      'Athletes',
      'Programs',
      'Exercises',
      'Settings',
    ]);
    expect(links().map((a) => a.getAttribute('href'))).toEqual([
      '/coach/athletes',
      '/coach/programs',
      '/coach/exercises',
      '/coach/settings',
    ]);
  });

  it('marks the current page with aria-current, and only that one', async () => {
    await open('/coach/programs', 0);

    expect(current().map((a) => a.textContent)).toEqual([expect.stringContaining('Programs')]);
  });

  it('keeps Athletes marked on the page of one athlete', async () => {
    await open('/coach/athletes/4f1d?tab=log', 0);

    expect(current().map((a) => a.textContent)).toEqual([expect.stringContaining('Athletes')]);
  });

  it('shows the count of pending requests on Athletes, and says what it counts', async () => {
    await open('/coach/programs', 3);

    const athletes = links()[0];
    expect(athletes.querySelector('.badge')!.textContent).toBe('3');
    expect(athletes.textContent).toContain('3 pending requests');
  });

  it('says "1 pending request" for one', async () => {
    await open('/coach/programs', 1);

    expect(links()[0].textContent).toContain('1 pending request');
    expect(links()[0].textContent).not.toContain('requests');
  });

  it('shows no badge when nothing is pending', async () => {
    await open('/coach/programs', 0);

    expect(nav().querySelector('.badge')).toBeNull();
  });

  it('follows the count the athletes page reports after an answer', async () => {
    await open('/coach/athletes', 2);

    TestBed.inject(PendingRequests).set(1);
    harness.detectChanges();

    expect(links()[0].querySelector('.badge')!.textContent).toBe('1');
  });

  it('has a banner, a navigation, a main to skip to, and the user menu', async () => {
    await open('/coach/athletes', 0);

    expect(page.querySelector('header')).not.toBeNull();
    expect(page.querySelector('main#main')).not.toBeNull();
    expect(page.querySelector('main h1')!.textContent).toBe('A page');
    expect(page.querySelector('header app-user-menu button')!.getAttribute('aria-label')).toBe(
      'Jordan Vale, Coach',
    );
  });
});
