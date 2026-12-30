import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MatDialog } from '@angular/material/dialog';
import { ActivatedRoute, convertToParamMap, provideRouter, Router } from '@angular/router';
import { of } from 'rxjs';
import { Exercise } from '../exercises/exercise-api';
import { ProgramSummary } from '../programs/program-api';
import { AdherenceReport } from './adherence-api';
import { AthleteMaxes } from './athlete-log-api';
import { AthletePage } from './athlete-page';
import { AthleteSession, CoachPlan, SessionInput } from './athlete-plan-api';
import { Subscription } from './subscription-api';
import { CoachSession, MarkedExercise } from './athlete-log-api';
import { coachSession, exercise as coachExercise, shortSession } from './test-sessions';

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

const TODAY = '2026-12-17';

const session = (
  id: string,
  on: string,
  week: number,
  extra: Partial<AthleteSession> = {},
): AthleteSession => ({
  id,
  assignmentId: 'as1',
  programId: 'p1',
  version: 2,
  week,
  session: 1,
  on,
  title: null,
  note: null,
  exercises: [
    {
      exerciseId: 'e1',
      sets: 5,
      reps: 5,
      restSeconds: 180,
      loadType: 'PERCENT_OF_MAX',
      loadValue: 80,
      note: null,
    },
  ],
  logged: false,
  editedByHand: false,
  ...extra,
});

/** Week 1 was logged, week 2 has a session nobody logged, today's and one edited by hand, week 3 is ahead. */
const PLAN: CoachPlan = {
  sessions: [
    session('x1', '2026-12-08', 1, { logged: true }),
    session('x2', '2026-12-10', 1, { logged: true }),
    session('x3', '2026-12-15', 2),
    session('x4', '2026-12-17', 2),
    session('x5', '2026-12-19', 2, { editedByHand: true, version: 1 }),
    session('x6', '2026-12-22', 3),
    session('x7', '2026-12-24', 3),
  ],
  outdatedEdits: ['x5'],
};

const REPORT: AdherenceReport = {
  cycles: [
    {
      assignmentId: 'as1',
      done: 1,
      planned: 4,
      weeks: [
        { week: 1, done: 1, planned: 2 },
        { week: 2, done: 0, planned: 2 },
      ],
    },
  ],
  sessions: PLAN.sessions.map((planned, index) => ({
    plannedSessionId: planned.id,
    assignmentId: 'as1',
    week: planned.week,
    on: planned.on,
    status: (['DONE', 'SHORT', 'MISSED', null, null, null, null] as const)[index],
  })),
};

const MAXES: AthleteMaxes = {
  current: [{ exerciseId: 'e1', kg: 145, on: '2026-12-13', source: 'TESTED' }],
  history: [{ exerciseId: 'e1', kg: 145, on: '2026-12-13', source: 'TESTED' }],
};

interface Answers {
  plan?: CoachPlan | null;
  sessions?: CoachSession[];
  report?: AdherenceReport;
}

describe('AthletePage', () => {
  let http: HttpTestingController;
  let fixture: ComponentFixture<AthletePage>;
  let page: HTMLElement;

  beforeEach(() => {
    vi.useFakeTimers();
    vi.setSystemTime(new Date(2026, 11, 17, 12));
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
  async function open({
    plan = PLAN,
    sessions = [],
    report = REPORT,
  }: Answers = {}): Promise<void> {
    fixture = TestBed.createComponent(AthletePage);
    page = fixture.nativeElement as HTMLElement;
    await vi.advanceTimersByTimeAsync(0);
    answerPlan(plan);
    http.expectOne('/api/v1/today').flush({ date: TODAY, zone: 'Europe/Paris' });
    http
      .expectOne(
        (r) => r.url === '/api/v1/coach/subscriptions' && r.params.get('status') === 'ACTIVE',
      )
      .flush([MARC]);
    http.expectOne({ method: 'GET', url: '/api/v1/programs' }).flush([BLOCK]);
    http.expectOne((r) => r.url === '/api/v1/exercises').flush([SQUAT, BENCH]);
    await settle();
    if (!plan) return;
    // The latest 92 days, ending a week past today (the API's, not the browser's).
    answerSessions(sessions);
    http.expectOne('/api/v1/athletes/a2/maxes').flush(MAXES);
    if (plan.sessions.length > 0) {
      http.expectOne('/api/v1/athletes/a2/adherence').flush(report);
    }
    await settle();
  }

  /** The page reads the sessions again, for their kilograms, each time the plan is read again. */
  function answerSessions(sessions: CoachSession[] = []): void {
    http
      .expectOne(
        (r) =>
          r.url === '/api/v1/athletes/a2/sessions' &&
          r.params.get('from') === '2026-09-24' &&
          r.params.get('to') === '2026-12-24',
      )
      .flush({ sessions });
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
  const text = (el: Element | null | undefined) => el?.textContent?.replace(/\s+/g, ' ').trim();
  const section = (heading: string) =>
    Array.from(page.querySelectorAll('section, details, app-athlete-maxes, app-athlete-log')).find(
      (el) => text(el.querySelector('h2'))?.startsWith(heading),
    )!;
  const openPlan = (): void => {
    page.querySelector<HTMLElement>('details.plan summary')!.click();
    fixture.detectChanges();
  };
  const planItem = (on: string) => page.querySelector(`li[aria-label="Session of ${on}"]`)!;
  const flags = (on: string) =>
    Array.from(planItem(on).querySelectorAll('.flag, app-status-chip')).map((flag) => text(flag));

  describe('for an athlete who is on track', () => {
    const SESSIONS = [shortSession('x1', '2026-12-08'), shortSession('x2', '2026-12-10')];

    it('answers "on track?" first: the name, where they are, then adherence, the last session, what is coming and the plan', async () => {
      await open({ sessions: SESSIONS });

      expect(text(page.querySelector('h1'))).toBe('Marc Active');
      expect(text(page.querySelector('.meta'))).toBe(
        'Strength block, version 2, week 2 of 3. Coached since Wed 2 Dec.',
      );
      const headings = Array.from(page.querySelectorAll('.main h2'), (h) => text(h));
      expect(headings.map((h) => h?.replace(/ (Thu|Wed|\d).*$/, ''))).toEqual([
        'Adherence',
        'Last session',
        'Coming up',
        'Full plan',
      ]);
      // The maxes sit in their own column, beside the rest.
      expect(text(page.querySelector('aside h2'))).toBe('Maxes');
      expect(text(page.querySelector('aside .max'))).toContain('Back Squat 145 kg');
    });

    it('shows the strip with a cell per planned session and the API’s status', async () => {
      await open({ sessions: SESSIONS });

      const kinds = Array.from(page.querySelectorAll('.cell'), (c) => c.getAttribute('data-kind'));
      expect(kinds).toEqual([
        'done',
        'short',
        'missed',
        'today',
        'upcoming',
        'upcoming',
        'upcoming',
      ]);
      expect(text(page.querySelector('.headline'))).toBe(
        '1 of 4 sessions done so far. Not logged: Tue 15 Dec.',
      );
    });

    it('shows the last logged session with planned and done side by side, and its short set', async () => {
      await open({ sessions: SESSIONS });

      const last = section('Last session');
      expect(text(last.querySelector('h2 small'))).toContain('Thu 10 Dec');
      expect(Array.from(last.querySelectorAll('.row .name'), (n) => text(n))).toEqual([
        'Back Squat',
        'Overhead Press',
        'Pull-Up',
      ]);
      expect(last.querySelectorAll('.set.short')).toHaveLength(1);
      expect(text(last.querySelector('.shortfall'))).toBe('Short: reps missing');
      expect(last.textContent).toContain('BW × 8');
    });

    it('lists what is coming: today first, then the next two, with edits and old versions named', async () => {
      await open({ sessions: SESSIONS });

      const items = Array.from(section('Coming up').querySelectorAll('.coming-item'));
      expect(items.map((item) => text(item.querySelector('.when')))).toEqual([
        'Today',
        'Sat 19 Dec',
        'Tue 22 Dec',
      ]);
      expect(text(items[1].querySelector('.what'))).toBe('Back Squat 5×5 Edited by hand Version 1');
    });

    it('never shows a % of max for a session to come: with no load from the API, the line has none', async () => {
      await open({ sessions: SESSIONS });

      expect(section('Coming up').textContent).not.toContain('%');
    });

    describe('what is coming, in the API’s targets', () => {
      const exercise = (name: string, id: string, extra: Partial<MarkedExercise>) => ({
        ...coachExercise({ exerciseId: id, name, sets: 3, reps: 8 }),
        ...extra,
      });
      const TO_COME = [
        coachSession(
          'x4',
          '2026-12-17',
          [
            exercise('Back Squat', 'e1', { target: { kind: 'KG', value: 112.5 } }),
            exercise('Overhead Press', 'e2', {
              loadValue: 70,
              target: { kind: 'NO_MAX', value: null },
            }),
            exercise('Barbell Row', 'e3', {
              loadType: 'RPE',
              loadValue: 8,
              target: { kind: 'RPE', value: 8 },
            }),
          ],
          false,
        ),
      ];

      it('shows the kilograms the API computed, an RPE as RPE, and says when there is no max', async () => {
        await open({ sessions: [...SESSIONS, ...TO_COME] });

        const today = page.querySelector('.coming-item')!;
        expect(Array.from(today.querySelectorAll('.line'), (line) => text(line))).toEqual([
          'Back Squat 3×8 · 112.5 kg',
          'Overhead Press 3×8 · 70 % of max, no max yet',
          'Barbell Row 3×8 · RPE 8',
        ]);
        expect(today.querySelectorAll('.line.no-max')).toHaveLength(1);
        expect(text(today.querySelector('.no-max'))).toContain('no max yet');
      });

      it('says "no max yet" as the last session does, in the same words', async () => {
        await open({ sessions: [...SESSIONS, ...TO_COME] });

        expect(section('Coming up').textContent).toContain(
          'Overhead Press 3×8 · 70 % of max, no max yet',
        );
        expect(page.textContent).not.toContain('NaN');
      });

      it('reads the sessions again after an edit, so the kilograms follow the new load', async () => {
        await open({ sessions: [...SESSIONS, ...TO_COME] });
        button('Edit next session').click();
        await settle();
        button('Save session').click();
        await settle();
        http
          .expectOne({ method: 'PUT', url: '/api/v1/athletes/a2/plan/sessions/x4' })
          .flush(session('x4', TODAY, 2, { editedByHand: true }));
        await settle();
        answerPlan(PLAN);
        const moved = structuredClone(TO_COME);
        moved[0].exercises[0].target = { kind: 'KG', value: 120 };
        answerSessions([...SESSIONS, ...moved]);
        await settle();

        expect(text(page.querySelector('.coming-item .line'))).toBe('Back Squat 3×8 · 120 kg');
      });
    });

    it('keeps the earlier logged sessions behind a button, and reads them only then', async () => {
      await open({ sessions: SESSIONS });
      expect(page.querySelector('app-athlete-log')).toBeNull();

      button('All logged sessions').click();
      await settle();
      http.expectOne((r) => r.url === '/api/v1/athletes/a2/sessions').flush({ sessions: SESSIONS });
      await settle();

      expect(page.querySelectorAll('app-athlete-log .log')).toHaveLength(2);
      expect(button('Hide logged sessions')).toBeDefined();
    });
  });

  describe('for an athlete with missed sessions', () => {
    it('shows each missed day in the strip and in words', async () => {
      await open({
        report: {
          cycles: [
            { assignmentId: 'as1', done: 0, planned: 3, weeks: [{ week: 2, done: 0, planned: 3 }] },
          ],
          sessions: PLAN.sessions.slice(0, 5).map((planned, index) => ({
            plannedSessionId: planned.id,
            assignmentId: 'as1',
            week: planned.week,
            on: planned.on,
            status: (['MISSED', 'MISSED', 'MISSED', null, null] as const)[index],
          })),
        },
      });

      expect(page.querySelectorAll('.cell[data-kind="missed"]')).toHaveLength(3);
      expect(text(page.querySelector('.headline'))).toBe(
        '0 of 3 sessions done so far. Not logged: Tue 8 Dec, Thu 10 Dec, Tue 15 Dec.',
      );
    });
  });

  describe('for an athlete with no plan', () => {
    const NO_PLAN: CoachPlan = { sessions: [], outdatedEdits: [] };

    it('says so, with no strip, no coming sessions and nothing to edit', async () => {
      await open({ plan: NO_PLAN });

      expect(text(page.querySelector('.meta'))).toBe(
        'No program assigned yet. Coached since Wed 2 Dec.',
      );
      expect(text(section('No program assigned yet'))).toContain('Assign a program');
      expect(page.querySelector('.cell, app-athlete-adherence, details.plan')).toBeNull();
      expect(button('Edit next session').disabled).toBe(true);
      // The maxes belong to the athlete, not to a plan.
      expect(text(page.querySelector('aside .max'))).toContain('Back Squat 145 kg');
    });
  });

  describe('for an athlete who has logged nothing', () => {
    it('says so under "Last session" and still shows the plan', async () => {
      await open({ sessions: [] });

      expect(text(section('Last session').querySelector('.empty'))).toBe(
        'Nothing logged yet. The first log shows here, beside the plan.',
      );
      expect(section('Last session').querySelector('app-logged-session')).toBeNull();
      expect(section('Last session').querySelector('button')).toBeNull();
      expect(page.querySelectorAll('.coming-item')).toHaveLength(3);
    });
  });

  describe('the full plan', () => {
    it('is grouped by week and names a version only where it changed', async () => {
      await open();
      openPlan();

      expect(
        Array.from(page.querySelectorAll('.week h3'), (h) =>
          text(h)?.replace(/ (Tue|Thu|Sat).*$/, ''),
        ),
      ).toEqual(['Week 1', 'Week 2', 'Week 3']);
      const where = (on: string) => text(planItem(on).querySelector('.where'));
      expect(where('2026-12-08')).toBe('Session 1');
      expect(where('2026-12-15')).toBe('Session 1');
      expect(where('2026-12-19')).toBe('Session 1, version 1');
      expect(text(page.querySelector('.meta'))).toContain('version 2');
    });

    it('flags the sessions logged, edited by hand and edited before the latest version', async () => {
      await open();
      openPlan();

      expect(flags('2026-12-08')).toEqual(['Logged']);
      expect(flags('2026-12-19')).toEqual(['Edited by hand', 'Edited before the latest version']);
      expect(flags('2026-12-22')).toEqual([]);
      expect(text(planItem('2026-12-22').querySelector('.exercises'))).toBe(
        'Back Squat 5 × 5, rest 180 s, 80 % of max',
      );
    });

    it('offers no edit for a logged session', async () => {
      await open();
      openPlan();

      expect(planItem('2026-12-08').querySelector('button')).toBeNull();
    });
  });

  describe('editing', () => {
    async function save(on: string, label: string): Promise<void> {
      button(label).click();
      await settle();
      const sets = page.querySelector<HTMLInputElement>(
        `li[aria-label="${on}"] input[type=number], app-session-form input[type=number]`,
      )!;
      expect(sets.value).toBe('5');
      sets.value = '4';
      sets.dispatchEvent(new Event('input'));
      button('Save session').click();
      await settle();
    }

    it('makes "Edit next session" the main action: it opens today’s session under "Coming up"', async () => {
      await open();
      const next = button('Edit next session');
      expect(next.classList).toContain('mat-mdc-unelevated-button');

      next.click();
      await settle();

      expect(section('Coming up').querySelector('app-session-form')).not.toBeNull();
      expect(page.querySelectorAll('app-session-form')).toHaveLength(1);
    });

    it('edits one upcoming session for this athlete and reads the plan again', async () => {
      await open();

      await save('2026-12-17', 'Edit next session');
      const put = http.expectOne({ method: 'PUT', url: '/api/v1/athletes/a2/plan/sessions/x4' });
      expect(put.request.body).toEqual({
        title: null,
        note: null,
        exercises: [
          {
            exerciseId: 'e1',
            sets: 4,
            reps: 5,
            restSeconds: 180,
            loadType: 'PERCENT_OF_MAX',
            loadValue: 80,
            note: null,
          },
        ],
      });
      put.flush(session('x4', TODAY, 2, { editedByHand: true }));
      await settle();
      answerPlan({
        sessions: PLAN.sessions.map((s) => (s.id === 'x4' ? { ...s, editedByHand: true } : s)),
        outdatedEdits: ['x5'],
      });
      answerSessions();
      await settle();

      expect(page.querySelector('app-session-form')).toBeNull();
      expect(text(section('Coming up').querySelector('.what'))).toContain('Edited by hand');
    });

    it('changes the title and notes of one session for this athlete', async () => {
      const noted = session('x4', '2026-12-17', 2, {
        title: 'Heavy lower',
        note: 'Long warm-up today.',
      });
      noted.exercises[0].note = 'Keep the bar close.';
      await open({
        plan: { ...PLAN, sessions: PLAN.sessions.map((s) => (s.id === 'x4' ? noted : s)) },
      });
      button('Edit next session').click();
      await settle();
      const form = page.querySelector('app-session-form')!;
      const title = form.querySelector<HTMLInputElement>('.session-notes input')!;
      const [note, cue] = Array.from(form.querySelectorAll<HTMLTextAreaElement>('textarea'));
      expect([title.value, note.value, cue.value]).toEqual([
        'Heavy lower',
        'Long warm-up today.',
        'Keep the bar close.',
      ]);
      expect(title.maxLength).toBe(80);
      expect(note.maxLength).toBe(1000);
      expect(cue.maxLength).toBe(500);

      title.value = 'Heavy lower, knee';
      title.dispatchEvent(new Event('input'));
      cue.value = 'Box squat instead.\nSit back to the box.';
      cue.dispatchEvent(new Event('input'));
      button('Save session').click();
      await settle();

      const put = http.expectOne({ method: 'PUT', url: '/api/v1/athletes/a2/plan/sessions/x4' });
      const body = put.request.body as SessionInput;
      expect(body.title).toBe('Heavy lower, knee');
      expect(body.note).toBe('Long warm-up today.');
      expect(body.exercises[0].note).toBe('Box squat instead.\nSit back to the box.');
      put.flush({ ...noted, editedByHand: true });
      await settle();
      answerPlan(PLAN);
      answerSessions();
      await settle();
    });

    it('edits a session from the full plan, in the plan', async () => {
      await open();
      openPlan();

      button('Edit session of 2026-12-22').click();
      await settle();

      expect(planItem('2026-12-22').querySelector('app-session-form')).not.toBeNull();
      expect(section('Coming up').querySelector('app-session-form')).toBeNull();
    });

    it('shows which field the API refused', async () => {
      await open();
      openPlan();

      button('Edit session of 2026-12-22').click();
      await settle();
      button('Save session').click();
      await settle();
      http
        .expectOne({ method: 'PUT', url: '/api/v1/athletes/a2/plan/sessions/x6' })
        .flush(
          { status: 400, errors: [{ field: 'exercises[0].sets', message: 'must be at most 20' }] },
          { status: 400, statusText: 'Bad Request' },
        );
      await settle();

      expect(planItem('2026-12-22').querySelector('mat-error')?.textContent?.trim()).toBe(
        'must be at most 20',
      );
      expect(planItem('2026-12-22').querySelector('form')).not.toBeNull();
    });

    it('says so when the athlete logged the session meanwhile, and reads the plan again', async () => {
      await open();
      openPlan();

      button('Edit session of 2026-12-22').click();
      await settle();
      button('Save session').click();
      await settle();
      http
        .expectOne({ method: 'PUT', url: '/api/v1/athletes/a2/plan/sessions/x6' })
        .flush(
          { status: 409, detail: 'The athlete logged this session. It keeps what was planned.' },
          { status: 409, statusText: 'Conflict' },
        );
      await settle();
      answerPlan({
        sessions: PLAN.sessions.map((s) => (s.id === 'x6' ? { ...s, logged: true } : s)),
        outdatedEdits: [],
      });
      answerSessions();
      await settle();

      expect(flags('2026-12-22')).toEqual(['Logged']);
    });

    it('drops a hand edit so the session follows the program again', async () => {
      await open();
      openPlan();

      button('Follow the program again on 2026-12-19').click();
      await settle();
      http
        .expectOne({ method: 'DELETE', url: '/api/v1/athletes/a2/plan/sessions/x5' })
        .flush(null, { status: 204, statusText: 'No Content' });
      await settle();
      answerPlan({
        sessions: PLAN.sessions.map((s) =>
          s.id === 'x5' ? { ...s, editedByHand: false, version: 2 } : s,
        ),
        outdatedEdits: [],
      });
      answerSessions();
      await settle();

      expect(flags('2026-12-19')).toEqual([]);
    });
  });

  describe('ending the subscription', () => {
    const dialogButton = (label: string) =>
      Array.from(document.querySelectorAll<HTMLButtonElement>('mat-dialog-container button')).find(
        (b) => b.textContent?.trim() === label,
      )!;
    const menuItem = () =>
      document.querySelector<HTMLButtonElement>('.mat-mdc-menu-panel button[mat-menu-item]')!;

    async function openMenu(): Promise<void> {
      button('More actions').click();
      await settle();
    }

    it('is not a header button: it sits in the "More" menu', async () => {
      await open();

      expect(
        Array.from(page.querySelectorAll('.head button'), (b) => text(b)).filter(
          (label) => label === 'End subscription',
        ),
      ).toEqual([]);
      await openMenu();
      expect(text(menuItem())).toBe('End subscription');
    });

    it('asks first, and does nothing when the coach keeps the athlete', async () => {
      await open();

      await openMenu();
      menuItem().click();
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

      await openMenu();
      menuItem().click();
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
    await open({ plan: null });

    expect(page.querySelector('[role=alert]')?.textContent).toContain(
      'not one of your active athletes',
    );
    expect(page.querySelector('h1')).toBeNull();
  });
});
