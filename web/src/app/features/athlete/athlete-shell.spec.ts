import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { Session } from '../../core/auth/session';
import { fakeToken } from '../../core/auth/test-tokens';
import { AthleteShell } from './athlete-shell';

@Component({ template: '<h1>A page</h1>' })
class Page {}

describe('AthleteShell', () => {
  let http: HttpTestingController;
  let harness: RouterTestingHarness;
  let page: HTMLElement;

  beforeEach(async () => {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([
          {
            path: 'athlete',
            component: AthleteShell,
            children: [
              { path: '', component: Page },
              { path: 'sessions/:id', component: Page },
              { path: 'maxes', component: Page },
              { path: 'coaches', component: Page },
              { path: 'coaches/:id', component: Page },
            ],
          },
        ]),
        provideHttpClient(),
        provideHttpClientTesting(),
      ],
    });
    TestBed.inject(Session).start(fakeToken('ATHLETE'), { demo: true });
    http = TestBed.inject(HttpTestingController);
    harness = await RouterTestingHarness.create();
  });

  afterEach(() => TestBed.inject(Session).end());

  async function open(url: string): Promise<void> {
    await harness.navigateByUrl(url);
    http.expectOne('/api/v1/me').flush({ id: 'x', role: 'ATHLETE', name: 'Sam Okafor' });
    await harness.fixture.whenStable();
    harness.detectChanges();
    page = harness.fixture.nativeElement as HTMLElement;
  }

  const links = () =>
    Array.from(page.querySelectorAll<HTMLAnchorElement>('nav[aria-label="Main"] a'));
  const current = () =>
    links()
      .filter((a) => a.getAttribute('aria-current') === 'page')
      .map((a) => a.textContent!.trim());

  it('offers Today, Maxes and Coach, with no count', async () => {
    await open('/athlete');

    expect(links().map((a) => a.textContent!.trim())).toEqual(['Today', 'Maxes', 'Coach']);
    expect(links().map((a) => a.getAttribute('href'))).toEqual([
      '/athlete',
      '/athlete/maxes',
      '/athlete/coaches',
    ]);
    expect(page.querySelector('nav .badge')).toBeNull();
  });

  it('marks Today on the home page, and Today alone: it is not a prefix of every page', async () => {
    await open('/athlete');

    expect(current()).toEqual(['Today']);
  });

  it('keeps Today marked on a session, which belongs to the day', async () => {
    await open('/athlete/sessions/9c2e?on=2026-12-15');

    expect(current()).toEqual(['Today']);
  });

  it('marks Maxes on the maxes page', async () => {
    await open('/athlete/maxes');

    expect(current()).toEqual(['Maxes']);
  });

  it('marks Coach on the directory and on a coach profile', async () => {
    await open('/athlete/coaches');
    expect(current()).toEqual(['Coach']);

    await harness.navigateByUrl('/athlete/coaches/77ab');
    harness.detectChanges();
    expect(current()).toEqual(['Coach']);
  });

  it('shows the demo label to a demo account, in the menu', async () => {
    await open('/athlete');

    const button = page.querySelector('header app-user-menu button')!;
    expect(button.getAttribute('aria-label')).toBe('Sam Okafor, Athlete, demo account');
  });

  it('has a banner, a navigation and a main to skip to', async () => {
    await open('/athlete');

    expect(page.querySelector('header')).not.toBeNull();
    expect(page.querySelectorAll('nav[aria-label="Main"]').length).toBe(1);
    expect(page.querySelector('main#main h1')).not.toBeNull();
  });
});
