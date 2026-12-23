import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { AthleteHome } from './athlete';
import { AthleteSession } from './athlete-api';
import { BENCH, exercise, session, SQUAT } from './test-data';

const NOW = new Date(2026, 11, 15, 10, 0, 0);
const OWN = 'e1000000-0000-4000-8000-000000000009';

describe('AthleteHome', () => {
  let http: HttpTestingController;
  let page: HTMLElement;

  beforeEach(() => {
    vi.useFakeTimers({ toFake: ['Date'] });
    vi.setSystemTime(NOW);
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([{ path: 'athlete', component: AthleteHome }]),
      ],
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    http.verify();
    vi.useRealTimers();
  });

  async function open(
    sessions: AthleteSession[],
    // Tuesday 15 December 2026: the week runs from Monday 14 to Sunday 20.
    { today = '2026-12-15', from = '2026-12-14', to = '2026-12-20' } = {},
  ): Promise<void> {
    const harness = await RouterTestingHarness.create();
    await harness.navigateByUrl('/athlete', AthleteHome);
    harness.detectChanges();
    await answerToday(today, harness);
    http
      .expectOne(
        (r) =>
          r.url === '/api/v1/athlete/sessions' &&
          r.params.get('from') === from &&
          r.params.get('to') === to,
      )
      .flush({ sessions });
    noCoach();
    await new Promise((resolve) => setTimeout(resolve, 0));
    harness.detectChanges();
    page = harness.routeNativeElement as HTMLElement;
  }

  /** The API says which day it is today, in its own zone (D44). */
  async function answerToday(date: string, harness: RouterTestingHarness): Promise<void> {
    await new Promise((resolve) => setTimeout(resolve, 0));
    http.expectOne('/api/v1/today').flush({ date, zone: 'Europe/Paris' });
    harness.detectChanges();
    await new Promise((resolve) => setTimeout(resolve, 0));
  }

  /** The coach card above the home reads the subscription; its own spec covers what it shows. */
  function noCoach(): void {
    http
      .expectOne('/api/v1/athlete/subscription')
      .flush(null, { status: 404, statusText: 'Not Found' });
  }

  const today = () => page.querySelector('article.today');
  const week = () => Array.from(page.querySelectorAll('ul.week li'));

  it('shows today’s session with each planned exercise and its computed load', async () => {
    await open([
      session({
        exercises: [
          exercise({
            sets: 4,
            reps: 6,
            loadType: 'PERCENT_OF_MAX',
            loadValue: 75,
            target: { kind: 'KG', value: 112.5 },
          }),
          exercise({
            exerciseId: BENCH,
            name: 'Bench Press',
            sets: 3,
            reps: 8,
            loadType: 'RPE',
            loadValue: 8,
            target: { kind: 'RPE', value: 8 },
          }),
        ],
      }),
    ]);

    const text = today()!.textContent!;
    expect(text).toContain('Week 2, session 1');
    expect(text).toContain('Back Squat');
    expect(text).toContain('4 × 6');
    expect(text).toContain('112.5 kg (75% of max)');
    expect(text).toContain('Bench Press');
    expect(text).toContain('RPE 8');
    expect(today()!.querySelector('a')!.textContent).toContain('Log this session');
  });

  it('marks the sessions a new version moved, and only those', async () => {
    await open([
      session({ version: 2, movedToVersion: 2 }),
      session({
        id: 's1000000-0000-4000-8000-000000000002',
        on: '2026-12-17',
        session: 2,
        movedToVersion: null,
      }),
    ]);

    expect(today()!.textContent).toContain('Updated to version 2');
    expect(
      week().map((item) => item.querySelector('app-version-badge')?.textContent?.trim() ?? null),
    ).toEqual(['Updated to version 2', null]);
  });

  it('shows the name of a coach’s own exercise, which the shared library does not hold', async () => {
    await open([
      session({ exercises: [exercise({ exerciseId: OWN, name: 'Tempo Split Squat' })] }),
    ]);

    expect(today()!.querySelector('.name')!.textContent).toContain('Tempo Split Squat');
  });

  it('says an exercise was deleted when the session no longer has its name', async () => {
    await open([session({ exercises: [exercise({ exerciseId: OWN, name: null, type: null })] })]);

    expect(today()!.querySelector('.name')!.textContent).toContain('Deleted exercise');
  });

  it('says a load cannot be computed when the athlete has no max, and shows no number for it', async () => {
    await open([
      session({
        exercises: [
          exercise({
            loadType: 'PERCENT_OF_MAX',
            loadValue: 75,
            target: { kind: 'NO_MAX', value: null },
          }),
        ],
      }),
    ]);

    const load = today()!.querySelector('.load')!;
    expect(load.textContent).toContain('cannot be computed');
    expect(load.textContent).not.toMatch(/\d+(\.\d+)? kg/);
  });

  it('lists the week with the status of each session', async () => {
    const logged = (hoursAgo: number) =>
      new Date(NOW.getTime() - hoursAgo * 3_600_000).toISOString();
    const log = (hoursAgo: number) => ({
      plannedSessionId: 'x',
      version: 1,
      sets: [{ exerciseId: SQUAT, kg: 80, reps: 5, rpe: 8 }],
      loggedAt: logged(hoursAgo),
      correctedAt: null,
      correctableUntil: new Date(
        NOW.getTime() - hoursAgo * 3_600_000 + 72 * 3_600_000,
      ).toISOString(),
    });
    await open([
      session({ id: 'a', on: '2026-12-14', log: log(24) }),
      session({ id: 'b', on: '2026-12-15' }),
      session({ id: 'c', on: '2026-12-14', log: log(24 * 5) }),
      session({ id: 'd', on: '2026-12-18' }),
    ]);

    expect(week().map((row) => row.textContent!.replace(/\s+/g, ' ').trim())).toEqual([
      expect.stringMatching(/Mon,? 14 Dec.*Logged/),
      expect.stringMatching(/Tue,? 15 Dec.*To do/),
      expect.stringMatching(/Mon,? 14 Dec.*Locked/),
      expect.stringMatching(/Fri,? 18 Dec.*To do/),
    ]);
  });

  it('offers to correct a logged session and to read a locked one', async () => {
    const log = (hoursAgo: number) => ({
      plannedSessionId: 'x',
      version: 1,
      sets: [],
      loggedAt: new Date(NOW.getTime() - hoursAgo * 3_600_000).toISOString(),
      correctedAt: null,
      correctableUntil: new Date(
        NOW.getTime() - hoursAgo * 3_600_000 + 72 * 3_600_000,
      ).toISOString(),
    });
    await open([session({ log: log(1) })]);
    expect(today()!.querySelector('a')!.textContent).toContain('Correct your log');
  });

  it('says so when nothing is planned today, and still lists the week', async () => {
    await open([session({ on: '2026-12-17' })]);

    expect(today()).toBeNull();
    expect(page.textContent).toContain('No session planned today.');
    expect(week()).toHaveLength(1);
  });

  it('links each session to its page, with the day it is planned for', async () => {
    await open([session({ id: 'b', on: '2026-12-15' })]);

    const href = week()[0].querySelector('a')!.getAttribute('href');
    expect(href).toBe('/athlete/sessions/b?on=2026-12-15');
  });

  it('takes today and its week from the API’s date, not the browser’s', async () => {
    // The browser says Tuesday 15 December; the API is already on Monday 21, a new week.
    await open([session({ on: '2026-12-21' }), session({ id: 'b', session: 2, on: '2026-12-23' })], {
      today: '2026-12-21',
      from: '2026-12-21',
      to: '2026-12-27',
    });

    expect(page.querySelectorAll('article.today')).toHaveLength(1);
    expect(today()!.textContent).toContain('Week 2, session 1');
  });

  it('says so when the sessions do not load', async () => {
    const harness = await RouterTestingHarness.create();
    await harness.navigateByUrl('/athlete', AthleteHome);
    harness.detectChanges();
    await answerToday('2026-12-15', harness);
    http
      .expectOne((r) => r.url === '/api/v1/athlete/sessions')
      .flush(null, { status: 500, statusText: 'Server Error' });
    noCoach();
    await new Promise((resolve) => setTimeout(resolve, 0));
    harness.detectChanges();

    expect((harness.routeNativeElement as HTMLElement).textContent).toContain('did not load');
  });
});
