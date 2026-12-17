import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { AthleteSession, MaxEntry, SessionLog } from '../../athlete/athlete-api';
import { AthleteLog } from './athlete-log';
import { AthleteMaxes } from './athlete-log-api';

const NAMES = new Map([
  ['e1', 'Back Squat'],
  ['e2', 'Bench Press'],
]);

const LOG: SessionLog = {
  plannedSessionId: 'x1',
  version: 2,
  sets: [
    { exerciseId: 'e1', kg: 112.5, reps: 5, rpe: 8 },
    { exerciseId: 'e1', kg: 115, reps: 4, rpe: 9.5 },
  ],
  loggedAt: '2026-12-14T18:00:00Z',
  correctedAt: null,
  correctableUntil: '2026-12-17T18:00:00Z',
};

const session = (id: string, on: string, log: SessionLog | null): AthleteSession => ({
  id,
  programId: 'p1',
  version: 2,
  week: 1,
  session: 1,
  on,
  editedByHand: false,
  movedToVersion: null,
  exercises: [
    {
      exerciseId: 'e1',
      name: 'Back Squat',
      type: 'WEIGHTED',
      sets: 2,
      reps: 5,
      restSeconds: 180,
      loadType: 'PERCENT_OF_MAX',
      loadValue: 80,
      target: { kind: 'KG', value: 120 },
    },
    {
      exerciseId: 'e2',
      name: 'Bench Press',
      type: 'WEIGHTED',
      sets: 3,
      reps: 8,
      restSeconds: 120,
      loadType: 'RPE',
      loadValue: 7,
      target: { kind: 'RPE', value: 7 },
    },
  ],
  log,
});

const max = (exerciseId: string, kg: number, on: string, source: MaxEntry['source']): MaxEntry => ({
  exerciseId,
  kg,
  on,
  source,
});

const MAXES: AthleteMaxes = {
  current: [max('e1', 145, '2026-12-13', 'TESTED'), max('e2', 92.5, '2026-12-01', 'ESTIMATED')],
  history: [
    max('e1', 145, '2026-12-13', 'TESTED'),
    max('e2', 92.5, '2026-12-01', 'ESTIMATED'),
    max('e1', 140, '2026-11-16', 'TESTED'),
  ],
};

describe('AthleteLog', () => {
  let http: HttpTestingController;
  let fixture: ComponentFixture<AthleteLog>;
  let page: HTMLElement;

  beforeEach(() => {
    vi.useFakeTimers();
    vi.setSystemTime(new Date(2026, 11, 16, 12));
    TestBed.configureTestingModule({
      imports: [AthleteLog],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    http.verify();
    vi.useRealTimers();
  });

  async function settle(): Promise<void> {
    await vi.advanceTimersByTimeAsync(0);
    fixture.detectChanges();
    await vi.advanceTimersByTimeAsync(0);
    fixture.detectChanges();
  }

  const expectSessions = (from: string, to: string) =>
    http.expectOne(
      (r) =>
        r.url === '/api/v1/athletes/a2/sessions' &&
        r.params.get('from') === from &&
        r.params.get('to') === to,
    );
  const expectMaxes = () => http.expectOne('/api/v1/athletes/a2/maxes');

  async function create(): Promise<void> {
    fixture = TestBed.createComponent(AthleteLog);
    fixture.componentRef.setInput('athleteId', 'a2');
    fixture.componentRef.setInput('exerciseNames', NAMES);
    page = fixture.nativeElement as HTMLElement;
    await settle();
  }

  async function open(sessions: AthleteSession[], maxes: AthleteMaxes = MAXES): Promise<void> {
    await create();
    // 92 days, the most the API takes, ending a week ahead: a session can be logged early.
    expectSessions('2026-09-23', '2026-12-23').flush({ sessions });
    expectMaxes().flush(maxes);
    await settle();
  }

  const text = (el: Element | null) => el?.textContent?.replace(/\s+/g, ' ').trim();
  const texts = (el: ParentNode, selector: string) =>
    Array.from(el.querySelectorAll(selector)).map((item) => text(item));
  const button = (label: string) =>
    Array.from(page.querySelectorAll('button')).find((b) => b.textContent?.trim() === label)!;
  const card = (on: string) => page.querySelector(`li[aria-label="Log of ${on}"]`)!;

  it('shows the logged sessions newest first, each set beside what was planned', async () => {
    await open([
      session('x0', '2026-12-07', LOG),
      session('x1', '2026-12-14', LOG),
      session('x2', '2026-12-21', null),
    ]);

    expect(
      Array.from(page.querySelectorAll('.log')).map((log) => log.getAttribute('aria-label')),
    ).toEqual(['Log of 2026-12-14', 'Log of 2026-12-07']);
    const [squat, bench] = Array.from(card('2026-12-14').querySelectorAll('.exercise'));
    expect(text(squat.querySelector('.name'))).toBe('Back Squat');
    expect(texts(squat, '.planned')).toEqual(['Planned: 2 × 5 at 80 % of max']);
    expect(texts(squat, '.sets li')).toEqual(['112.5 kg × 5 · RPE 8', '115 kg × 4 · RPE 9.5']);
    expect(texts(bench, '.planned')).toEqual(['Planned: 3 × 8 at RPE 7']);
    expect(text(bench.querySelector('.none'))).toBe('No set logged.');
  });

  it('says when a log was corrected', async () => {
    await open([session('x1', '2026-12-14', { ...LOG, correctedAt: '2026-12-15T08:00:00Z' })]);

    expect(text(card('2026-12-14').querySelector('.when'))).toContain('corrected');
  });

  it('shows the current max of each exercise with its history', async () => {
    await open([]);

    const maxes = Array.from(page.querySelectorAll('.max'));
    expect(maxes.map((item) => text(item.querySelector('.current')))).toEqual([
      'Back Squat 145 kg · Tested, 13 Dec 2026',
      'Bench Press 92.5 kg · Estimated from a set, 1 Dec 2026',
    ]);
    expect(texts(maxes[0], 'details li')).toEqual([
      '13 Dec 2026 · 145 kg · Tested',
      '16 Nov 2026 · 140 kg · Tested',
    ]);
  });

  it('says so when nothing is logged and no max is recorded', async () => {
    await open([session('x2', '2026-12-21', null)], { current: [], history: [] });

    expect(page.textContent).toContain(
      'No session from your plans was logged from 23 Sep 2026 to 23 Dec 2026.',
    );
    expect(page.textContent).toContain('No max recorded yet.');
  });

  it('reads the period before, then comes back', async () => {
    await open([]);
    expect(button('Later').disabled).toBe(true);

    button('Earlier').click();
    await settle();
    expectSessions('2026-06-23', '2026-09-22').flush({
      sessions: [session('x0', '2026-09-01', LOG)],
    });
    await settle();
    expect(card('2026-09-01')).not.toBeNull();

    button('Later').click();
    await settle();
    expectSessions('2026-09-23', '2026-12-23').flush({ sessions: [] });
    await settle();
    expect(button('Later').disabled).toBe(true);
  });

  it('says what did not load without inventing content', async () => {
    await create();
    expectSessions('2026-09-23', '2026-12-23').flush(
      { status: 404 },
      { status: 404, statusText: 'Not Found' },
    );
    expectMaxes().flush({ status: 500 }, { status: 500, statusText: 'Server Error' });
    await settle();

    expect(texts(page, '[role=alert]')).toEqual([
      'The logged sessions did not load. Reload the page to try again.',
      'The maxes did not load. Reload the page to try again.',
    ]);
    expect(page.querySelector('.log, .max')).toBeNull();
  });
});
