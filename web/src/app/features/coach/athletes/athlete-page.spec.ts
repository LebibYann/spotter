import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MatDialog } from '@angular/material/dialog';
import { ActivatedRoute, convertToParamMap, provideRouter, Router } from '@angular/router';
import { of } from 'rxjs';
import { Exercise } from '../exercises/exercise-api';
import { ProgramSummary } from '../programs/program-api';
import { AthletePage } from './athlete-page';
import { AthleteSession, CoachPlan } from './athlete-plan-api';
import { Subscription } from './subscription-api';

const SQUAT: Exercise = { id: 'e1', name: 'Back Squat', type: 'WEIGHTED', shared: true };
const BENCH: Exercise = { id: 'e2', name: 'Bench Press', type: 'WEIGHTED', shared: true };
const BLOCK: ProgramSummary = {
  id: 'p1',
  name: 'Strength block',
  status: 'PUBLISHED',
  latestVersion: 2,
};

const MARC: Subscription = {
  id: 's2',
  coachId: 'c1',
  coachName: 'Coach',
  athleteId: 'a2',
  athleteName: 'Marc Active',
  status: 'ACTIVE',
  requestedAt: '2026-12-01T10:00:00Z',
  startedAt: '2026-12-02T10:00:00Z',
  declinedAt: null,
  endedAt: null,
};

const session = (id: string, on: string, extra: Partial<AthleteSession> = {}): AthleteSession => ({
  id,
  assignmentId: 'as1',
  programId: 'p1',
  version: 2,
  week: 1,
  session: 1,
  on,
  exercises: [
    {
      exerciseId: 'e1',
      sets: 5,
      reps: 5,
      restSeconds: 180,
      loadType: 'PERCENT_OF_MAX',
      loadValue: 80,
    },
  ],
  logged: false,
  editedByHand: false,
  ...extra,
});

const PLAN: CoachPlan = {
  sessions: [
    session('x1', '2026-12-14', { logged: true }),
    session('x2', '2026-12-21', { editedByHand: true, version: 1 }),
    session('x3', '2026-12-28'),
  ],
  outdatedEdits: ['x2'],
};

describe('AthletePage', () => {
  let http: HttpTestingController;
  let fixture: ComponentFixture<AthletePage>;
  let page: HTMLElement;

  beforeEach(() => {
    vi.useFakeTimers();
    vi.setSystemTime(new Date(2026, 11, 16, 12));
    TestBed.configureTestingModule({
      imports: [AthletePage],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        {
          provide: ActivatedRoute,
          useValue: { snapshot: { paramMap: convertToParamMap({ id: 'a2' }) }, paramMap: of() },
        },
      ],
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    http.verify();
    TestBed.inject(MatDialog).closeAll();
    vi.useRealTimers();
  });

  async function settle(): Promise<void> {
    await vi.advanceTimersByTimeAsync(0);
    fixture.detectChanges();
    await vi.advanceTimersByTimeAsync(0);
    fixture.detectChanges();
  }

  /** Answers what the page reads when it opens; `plan` null is a 404. */
  async function open(plan: CoachPlan | null = PLAN): Promise<void> {
    fixture = TestBed.createComponent(AthletePage);
    page = fixture.nativeElement as HTMLElement;
    await vi.advanceTimersByTimeAsync(0);
    answerPlan(plan);
    http
      .expectOne(
        (r) => r.url === '/api/v1/coach/subscriptions' && r.params.get('status') === 'ACTIVE',
      )
      .flush([MARC]);
    http.expectOne({ method: 'GET', url: '/api/v1/programs' }).flush([BLOCK]);
    http.expectOne((r) => r.url === '/api/v1/exercises').flush([SQUAT, BENCH]);
    await settle();
    // Adherence and what the athlete logged have their own tests, beside their components.
    if (plan) {
      http.expectOne('/api/v1/athletes/a2/adherence').flush({
        cycles: [
          { assignmentId: 'as1', done: 1, planned: 1, weeks: [{ week: 1, done: 1, planned: 1 }] },
        ],
      });
      http.expectOne((r) => r.url === '/api/v1/athletes/a2/sessions').flush({ sessions: [] });
      http.expectOne('/api/v1/athletes/a2/maxes').flush({ current: [], history: [] });
      await settle();
    }
  }

  function answerPlan(plan: CoachPlan | null): void {
    const request = http.expectOne({ method: 'GET', url: '/api/v1/athletes/a2/plan' });
    if (plan) request.flush(plan);
    else request.flush({ status: 404 }, { status: 404, statusText: 'Not Found' });
  }

  const button = (label: string) =>
    Array.from(page.querySelectorAll('button')).find(
      (b) => b.getAttribute('aria-label') === label || b.textContent?.trim() === label,
    )!;
  const text = (el: Element | null) => el?.textContent?.replace(/\s+/g, ' ').trim();
  const flags = (on: string) =>
    Array.from(card(on).querySelectorAll('.flag, app-status-chip')).map((flag) => text(flag));
  const card = (on: string) => page.querySelector(`li[aria-label="Session of ${on}"]`)!;

  it('shows the athlete’s plan with logged and hand-edited sessions flagged', async () => {
    await open();

    expect(page.querySelector('h1')?.textContent).toBe('Marc Active');
    expect(flags('2026-12-14')).toEqual(['Logged']);
    expect(flags('2026-12-21')).toEqual(['Edited by hand', 'Edited before the latest version']);
    expect(flags('2026-12-28')).toEqual([]);
    expect(text(card('2026-12-28').querySelector('.exercises'))).toBe(
      'Back Squat 5 × 5, rest 180 s, 80 % of max',
    );
    expect(text(card('2026-12-28').querySelector('.where'))).toBe(
      'Strength block, version 2, week 1, session 1',
    );
  });

  it('shows the athlete’s adherence, naming each cycle from the plan', async () => {
    await open();

    const adherence = page.querySelector('[aria-label="Weekly adherence"]')!;
    expect(text(adherence.querySelector('h3'))).toBe('Strength block, from Mon 14 Dec');
    expect(text(adherence.querySelector('.total'))).toBe('Sessions done: 1 of 1');
  });

  it('offers no edit for a logged session', async () => {
    await open();

    expect(card('2026-12-14').querySelector('button')).toBeNull();
  });

  it('edits one upcoming session for this athlete and reads the plan again', async () => {
    await open();

    button('Edit session of 2026-12-28').click();
    await settle();
    const sets = card('2026-12-28').querySelector<HTMLInputElement>('input[type=number]')!;
    expect(sets.value).toBe('5');
    sets.value = '4';
    sets.dispatchEvent(new Event('input'));
    button('Save session').click();
    await settle();
    const put = http.expectOne({ method: 'PUT', url: '/api/v1/athletes/a2/plan/sessions/x3' });
    expect(put.request.body).toEqual({
      exercises: [
        {
          exerciseId: 'e1',
          sets: 4,
          reps: 5,
          restSeconds: 180,
          loadType: 'PERCENT_OF_MAX',
          loadValue: 80,
        },
      ],
    });
    put.flush(session('x3', '2026-12-28', { editedByHand: true }));
    await settle();
    answerPlan({
      sessions: [session('x3', '2026-12-28', { editedByHand: true })],
      outdatedEdits: [],
    });
    await settle();

    expect(card('2026-12-28').querySelector('form')).toBeNull();
    expect(flags('2026-12-28')).toEqual(['Edited by hand']);
  });

  it('shows which field the API refused', async () => {
    await open();

    button('Edit session of 2026-12-28').click();
    await settle();
    button('Save session').click();
    await settle();
    http
      .expectOne({ method: 'PUT', url: '/api/v1/athletes/a2/plan/sessions/x3' })
      .flush(
        { status: 400, errors: [{ field: 'exercises[0].sets', message: 'must be at most 20' }] },
        { status: 400, statusText: 'Bad Request' },
      );
    await settle();

    expect(card('2026-12-28').querySelector('mat-error')?.textContent?.trim()).toBe(
      'must be at most 20',
    );
    expect(card('2026-12-28').querySelector('form')).not.toBeNull();
  });

  it('says so when the athlete logged the session meanwhile, and reads the plan again', async () => {
    await open();

    button('Edit session of 2026-12-28').click();
    await settle();
    button('Save session').click();
    await settle();
    http
      .expectOne({ method: 'PUT', url: '/api/v1/athletes/a2/plan/sessions/x3' })
      .flush(
        { status: 409, detail: 'The athlete logged this session. It keeps what was planned.' },
        { status: 409, statusText: 'Conflict' },
      );
    await settle();
    answerPlan({ sessions: [session('x3', '2026-12-28', { logged: true })], outdatedEdits: [] });
    await settle();

    expect(flags('2026-12-28')).toEqual(['Logged']);
  });

  it('drops a hand edit so the session follows the program again', async () => {
    await open();

    button('Follow the program again on 2026-12-21').click();
    await settle();
    http
      .expectOne({ method: 'DELETE', url: '/api/v1/athletes/a2/plan/sessions/x2' })
      .flush(null, { status: 204, statusText: 'No Content' });
    await settle();
    answerPlan({ sessions: [session('x2', '2026-12-21')], outdatedEdits: [] });
    await settle();

    expect(flags('2026-12-21')).toEqual([]);
  });

  describe('ending the subscription', () => {
    const dialogButton = (label: string) =>
      Array.from(document.querySelectorAll<HTMLButtonElement>('mat-dialog-container button')).find(
        (b) => b.textContent?.trim() === label,
      )!;

    it('asks first, and does nothing when the coach keeps the athlete', async () => {
      await open();

      button('End subscription').click();
      await settle();
      expect(document.querySelector('mat-dialog-container')?.textContent).toContain(
        'Marc Active keeps their history',
      );
      dialogButton('Keep athlete').click();
      await settle();
      await vi.advanceTimersByTimeAsync(500);

      http.expectNone('/api/v1/subscriptions/s2/end');
      expect(document.querySelector('mat-dialog-container')).toBeNull();
    });

    it('ends it after the coach confirms, then goes back to the athletes', async () => {
      await open();
      const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);

      button('End subscription').click();
      await settle();
      dialogButton('End subscription').click();
      await settle();
      await vi.advanceTimersByTimeAsync(500);
      http
        .expectOne({ method: 'POST', url: '/api/v1/subscriptions/s2/end' })
        .flush({ ...MARC, status: 'ENDED' });
      await settle();

      expect(navigate).toHaveBeenCalledWith(['/coach/athletes']);
    });
  });

  it('answers a stranger’s athlete as not found', async () => {
    fixture = TestBed.createComponent(AthletePage);
    page = fixture.nativeElement as HTMLElement;
    await vi.advanceTimersByTimeAsync(0);
    answerPlan(null);
    http.expectOne((r) => r.url === '/api/v1/coach/subscriptions').flush([]);
    http.expectOne({ method: 'GET', url: '/api/v1/programs' }).flush([]);
    http.expectOne((r) => r.url === '/api/v1/exercises').flush([]);
    await settle();

    expect(page.querySelector('[role=alert]')?.textContent).toContain(
      'not one of your active athletes',
    );
    expect(page.querySelector('h1')).toBeNull();
  });
});
