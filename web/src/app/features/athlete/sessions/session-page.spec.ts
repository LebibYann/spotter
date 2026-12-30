import { provideHttpClient } from '@angular/common/http';
import {
  HttpTestingController,
  provideHttpClientTesting,
  TestRequest,
} from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { Session } from '../../../core/auth/session';
import { fakeToken } from '../../../core/auth/test-tokens';
import { AthleteSession, SessionLog } from '../athlete-api';
import { BENCH, exercise, session, SQUAT } from '../test-data';
import { SessionPage } from './session-page';

const SESSION_URL = '/api/v1/athlete/sessions';
const ID = session().id;
const NOW = new Date(2026, 11, 15, 10, 0, 0);
const ATHLETE = 'a1000000-0000-4000-8000-000000000001';

function logOf(overrides: Partial<SessionLog> = {}): SessionLog {
  return {
    plannedSessionId: ID,
    version: 1,
    sets: [{ exerciseId: SQUAT, kg: 80, reps: 5, rpe: 8 }],
    loggedAt: new Date(NOW.getTime() - 3_600_000).toISOString(),
    correctedAt: null,
    correctableUntil: new Date(NOW.getTime() + 71 * 3_600_000).toISOString(),
    ...overrides,
  };
}

describe('SessionPage', () => {
  let http: HttpTestingController;
  let harness: RouterTestingHarness;
  let page: HTMLElement;

  function configure(): void {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([{ path: 'athlete/sessions/:id', component: SessionPage }]),
      ],
    });
    http = TestBed.inject(HttpTestingController);
  }

  /**
   * A reload keeps what the browser stores (the refresh cookie and the draft) and nothing else. The app
   * then signs the same athlete in again from the cookie (D43).
   */
  function reload(): void {
    http.verify();
    TestBed.resetTestingModule();
    configure();
    TestBed.inject(Session).start(fakeToken('ATHLETE', 900, ATHLETE));
  }

  beforeEach(() => {
    vi.useFakeTimers({ toFake: ['Date'] });
    vi.setSystemTime(NOW);
    localStorage.clear();
    configure();
    TestBed.inject(Session).start(fakeToken('ATHLETE', 900, ATHLETE));
  });

  afterEach(() => {
    http.verify();
    TestBed.inject(Session).end();
    localStorage.clear();
    vi.useRealTimers();
  });

  async function settle(): Promise<void> {
    harness.detectChanges();
    await new Promise((resolve) => setTimeout(resolve, 0));
    harness.detectChanges();
  }

  function answerSession(planned: AthleteSession | null): void {
    http
      .expectOne(
        (r) =>
          r.method === 'GET' &&
          r.url === SESSION_URL &&
          r.params.get('from') === '2026-12-15' &&
          r.params.get('to') === '2026-12-15',
      )
      .flush({ sessions: planned ? [planned] : [] });
  }

  async function open(planned: AthleteSession | null): Promise<void> {
    harness = await RouterTestingHarness.create();
    await harness.navigateByUrl(`/athlete/sessions/${ID}?on=2026-12-15`, SessionPage);
    await settle();
    answerSession(planned);
    await settle();
    page = harness.routeNativeElement as HTMLElement;
  }

  const input = (label: string) =>
    page.querySelector<HTMLInputElement>(`input[aria-label="${label}"]`)!;
  const setValue = (label: string, value: string) => {
    const field = input(label);
    field.value = value;
    field.dispatchEvent(new Event('input', { bubbles: true }));
  };
  const submit = async () => {
    page.querySelector('form')!.dispatchEvent(new Event('submit'));
    await settle();
  };
  const saved = (method: string): TestRequest =>
    http.expectOne((r) => r.method === method && r.url === `${SESSION_URL}/${ID}/log`);

  it('prefills each set from the plan', async () => {
    await open(session({ exercises: [exercise({ sets: 3, reps: 5 })] }));

    for (const n of [1, 2, 3]) {
      expect(input(`Back Squat set ${n} kg`).value).toBe('80');
      expect(input(`Back Squat set ${n} reps`).value).toBe('5');
      expect(input(`Back Squat set ${n} RPE`).value).toBe('');
    }
    expect(input('Back Squat set 4 kg')).toBeNull();
    expect(page.textContent).toContain('Plan: 3 × 5 · 80 kg');
  });

  it('shows the coach’s title, session note and exercise notes as text, next to each exercise', async () => {
    await open(
      session({
        title: 'Heavy lower',
        note: 'Long warm-up today.\n<img src=x onerror=alert(1)>',
        exercises: [
          exercise({ note: 'Keep the bar close.' }),
          exercise({ exerciseId: BENCH, name: 'Bench Press', note: null }),
        ],
      }),
    );

    expect(page.querySelector('h1')?.textContent?.trim()).toBe('Heavy lower');
    expect(page.querySelector('.when')?.textContent).toContain('Week 2, session 1');
    const note = page.querySelector('section[aria-label="Note from your coach"]')!;
    expect(note.textContent?.trim()).toBe('Long warm-up today.\n<img src=x onerror=alert(1)>');
    expect(page.querySelector('img')).toBeNull();
    const squat = page.querySelector('section[aria-label="Back Squat"]')!;
    expect(squat.querySelector('h2 + .cue')?.textContent).toBe('Keep the bar close.');
    expect(page.querySelector('section[aria-label="Bench Press"] .cue')).toBeNull();
  });

  it('shows the notes of a locked session too', async () => {
    await open(
      session({
        exercises: [exercise({ note: 'Keep the bar close.' })],
        log: logOf({ correctableUntil: new Date(NOW.getTime() - 1000).toISOString() }),
      }),
    );

    expect(page.textContent).toContain('Locked.');
    expect(page.querySelector('section[aria-label="Back Squat"] .cue')?.textContent).toBe(
      'Keep the bar close.',
    );
  });

  it('keeps the week and session as the heading of a session with no title or note', async () => {
    await open(session());

    expect(page.querySelector('h1')?.textContent?.trim()).toBe('Week 2, session 1');
    expect(page.querySelector('section[aria-label="Note from your coach"]')).toBeNull();
    expect(page.querySelector('.cue')).toBeNull();
  });

  it('says a new version moved the session', async () => {
    await open(session({ version: 3, movedToVersion: 3 }));
    expect(page.querySelector('.head')!.textContent).toContain('Updated to version 3');
  });

  it('shows no badge on a session no version moved', async () => {
    await open(session());
    expect(page.querySelector('app-version-badge')).toBeNull();
  });

  it('prefills the computed load of a % of max and the RPE of an RPE plan', async () => {
    await open(
      session({
        exercises: [
          exercise({
            sets: 1,
            loadType: 'PERCENT_OF_MAX',
            loadValue: 75,
            target: { kind: 'KG', value: 85 },
          }),
          exercise({
            exerciseId: BENCH,
            name: 'Bench Press',
            sets: 1,
            loadType: 'RPE',
            loadValue: 8,
            target: { kind: 'RPE', value: 8 },
          }),
        ],
      }),
    );

    expect(input('Back Squat set 1 kg').value).toBe('85');
    expect(page.textContent).toContain('85 kg (75% of max)');
    expect(input('Bench Press set 1 kg').value).toBe('');
    expect(input('Bench Press set 1 RPE').value).toBe('8');
  });

  it('says a load cannot be computed without a max, shows no number and leaves kg empty', async () => {
    await open(
      session({
        exercises: [
          exercise({
            sets: 1,
            loadType: 'PERCENT_OF_MAX',
            loadValue: 75,
            target: { kind: 'NO_MAX', value: null },
          }),
        ],
      }),
    );

    expect(page.textContent).toContain('cannot be computed');
    expect(page.textContent).not.toMatch(/\d+ kg \(/);
    expect(input('Back Squat set 1 kg').value).toBe('');
    expect(
      page.querySelector<HTMLAnchorElement>('a[href*="/athlete/maxes"]')!.getAttribute('href'),
    ).toContain(`exercise=${SQUAT}`);
  });

  it('saves the sets as edited and then shows the log as correctable', async () => {
    await open(session({ exercises: [exercise({ sets: 2 })] }));

    setValue('Back Squat set 1 kg', '82.5');
    setValue('Back Squat set 1 reps', '4');
    setValue('Back Squat set 1 RPE', '8.5');
    setValue('Back Squat set 2 RPE', '9');
    await submit();

    const request = saved('POST');
    expect(request.request.body).toEqual({
      sets: [
        { exerciseId: SQUAT, kg: 82.5, reps: 4, rpe: 8.5 },
        { exerciseId: SQUAT, kg: 80, reps: 5, rpe: 9 },
      ],
    });
    request.flush(logOf(), { status: 201, statusText: 'Created' });
    await settle();
    answerSession(session({ exercises: [exercise({ sets: 2 })], log: logOf() }));
    await settle();

    expect(page.querySelector('[role=status]')!.textContent).toContain('Your session is logged.');
    expect(page.textContent).toContain('You can correct it until');
    expect(page.querySelector('button[type=submit]')!.textContent).toContain('Save correction');
  });

  it('does not send a set with an RPE that is not a half point, and says which set to fix', async () => {
    await open(session({ exercises: [exercise({ sets: 1 })] }));

    setValue('Back Squat set 1 RPE', '7.3');
    await submit();

    http.expectNone(`${SESSION_URL}/${ID}/log`);
    expect(page.textContent).toContain('Check set 1');
  });

  it('does not send a set with no RPE', async () => {
    await open(session({ exercises: [exercise({ sets: 1 })] }));

    await submit();

    http.expectNone(`${SESSION_URL}/${ID}/log`);
    expect(page.textContent).toContain('Some sets need a fix');
  });

  it('keeps what was typed and says so when the save fails', async () => {
    await open(session({ exercises: [exercise({ sets: 1 })] }));
    setValue('Back Squat set 1 RPE', '8');
    await submit();

    saved('POST').flush(null, { status: 500, statusText: 'Server Error' });
    await settle();

    expect(page.querySelector('[role=alert]')!.textContent).toContain('was not saved');
    expect(input('Back Squat set 1 RPE').value).toBe('8');
  });

  describe('a failed save', () => {
    async function saveSquatAndBench(): Promise<void> {
      await open(
        session({
          exercises: [
            exercise({ sets: 1 }),
            exercise({ exerciseId: BENCH, name: 'Bench Press', sets: 1 }),
          ],
        }),
      );
      setValue('Back Squat set 1 RPE', '8');
      setValue('Bench Press set 1 RPE', '9');
      await submit();
    }

    const alert = () => page.querySelector('.failure[role=alert]')!.textContent!;

    it('names the set and the field the API refused (400)', async () => {
      await saveSquatAndBench();

      saved('POST').flush(
        {
          title: 'Bad Request',
          detail: 'Invalid fields: sets[1].rpe.',
          errors: [{ field: 'sets[1].rpe', message: 'must be less than or equal to 10' }],
        },
        { status: 400, statusText: 'Bad Request' },
      );
      await settle();

      expect(alert()).toContain('Bench Press set 1');
      expect(alert()).toContain('RPE must be less than or equal to 10');
      expect(alert()).not.toContain('connection');
    });

    it('mentions the connection only when the request did not reach the API', async () => {
      await saveSquatAndBench();

      saved('POST').error(new ProgressEvent('error'));
      await settle();

      expect(alert()).toContain('Check your connection');
      expect(alert()).toContain('kept on this device');
    });

    it('does not blame the connection when the API fails (500)', async () => {
      await saveSquatAndBench();

      saved('POST').flush(null, { status: 500, statusText: 'Server Error' });
      await settle();

      expect(alert()).toContain('was not saved');
      expect(alert()).not.toContain('connection');
    });

    it('says the athlete is signed out when nobody signed in again (401)', async () => {
      await saveSquatAndBench();

      saved('POST').flush(null, { status: 401, statusText: 'Unauthorized' });
      await settle();

      expect(alert()).toContain('signed out');
      expect(alert()).not.toContain('connection');
    });
  });

  describe('the sets an athlete typed', () => {
    const planned = () => session({ exercises: [exercise({ sets: 2 })] });

    async function typeThenReload(): Promise<void> {
      await open(planned());
      setValue('Back Squat set 1 kg', '82.5');
      setValue('Back Squat set 1 RPE', '8');
      setValue('Back Squat set 2 RPE', '9');
      reload();
      await open(planned());
    }

    it('are restored after a reload', async () => {
      await typeThenReload();

      expect(input('Back Squat set 1 kg').value).toBe('82.5');
      expect(input('Back Squat set 1 RPE').value).toBe('8');
      expect(input('Back Squat set 2 RPE').value).toBe('9');
      expect(input('Back Squat set 2 kg').value).toBe('80');
    });

    it('are cleared once saved, so a reload shows the plan again', async () => {
      await open(planned());
      setValue('Back Squat set 1 RPE', '8');
      setValue('Back Squat set 2 RPE', '9');
      await submit();
      saved('POST').flush(logOf(), { status: 201, statusText: 'Created' });
      await settle();
      answerSession(session({ exercises: [exercise({ sets: 2 })], log: null }));
      await settle();

      reload();
      await open(planned());

      expect(input('Back Squat set 1 RPE').value).toBe('');
    });

    it('stay on the device and the page says so when the save fails', async () => {
      await open(planned());
      setValue('Back Squat set 1 RPE', '8');
      setValue('Back Squat set 2 RPE', '9');
      await submit();
      saved('POST').flush(null, { status: 500, statusText: 'Server Error' });
      await settle();

      expect(page.querySelector('[role=alert]')!.textContent).toContain('kept on this device');

      reload();
      await open(planned());
      expect(input('Back Squat set 1 RPE').value).toBe('8');
    });

    it('are not restored onto a session that moved to another version, and the page says so', async () => {
      await open(planned());
      setValue('Back Squat set 1 RPE', '8');
      reload();
      await open(session({ version: 2, movedToVersion: 2, exercises: [exercise({ sets: 2 })] }));

      expect(input('Back Squat set 1 RPE').value).toBe('');
      expect(page.textContent).toContain('Sets you typed for version 1 of this session were not restored');
    });

    it('are not shown to another athlete', async () => {
      await open(planned());
      setValue('Back Squat set 1 RPE', '8');
      reload();
      TestBed.inject(Session).start(fakeToken('ATHLETE', 900, 'a1000000-0000-4000-8000-000000000002'));
      await open(planned());

      expect(input('Back Squat set 1 RPE').value).toBe('');
      expect(page.textContent).not.toContain('were not restored');
    });

    it('ignore a draft that is not a draft', async () => {
      localStorage.setItem(`spotter.draft.${ATHLETE}.${ID}.1`, '{"not":"a draft"}');
      await open(planned());

      expect(input('Back Squat set 1 RPE').value).toBe('');
    });
  });

  it('shows the existing log when the API says the session is already logged', async () => {
    await open(session({ exercises: [exercise({ sets: 1 })] }));
    setValue('Back Squat set 1 RPE', '8');
    await submit();

    saved('POST').flush({ title: 'Conflict' }, { status: 409, statusText: 'Conflict' });
    await settle();
    answerSession(session({ exercises: [exercise({ sets: 1 })], log: logOf() }));
    await settle();

    expect(page.textContent).toContain('already logged');
    expect(input('Back Squat set 1 RPE').value).toBe('8');
    expect(page.querySelector('button[type=submit]')!.textContent).toContain('Save correction');
  });

  describe('a logged session', () => {
    const logged = (log: SessionLog) => session({ exercises: [exercise({ sets: 1 })], log });

    it('starts from what was logged and sends a correction with PUT', async () => {
      await open(logged(logOf({ sets: [{ exerciseId: SQUAT, kg: 77.5, reps: 6, rpe: 7.5 }] })));

      expect(input('Back Squat set 1 kg').value).toBe('77.5');
      expect(input('Back Squat set 1 RPE').value).toBe('7.5');

      setValue('Back Squat set 1 reps', '5');
      await submit();

      const request = saved('PUT');
      expect(request.request.body).toEqual({
        sets: [{ exerciseId: SQUAT, kg: 77.5, reps: 5, rpe: 7.5 }],
      });
      request.flush(logOf());
      await settle();
      answerSession(logged(logOf()));
      await settle();

      expect(page.textContent).toContain('Your log is corrected.');
    });

    it('is locked once the correction window has closed: no form, the sets read only', async () => {
      await open(logged(logOf({ correctableUntil: new Date(NOW.getTime() - 1000).toISOString() })));

      expect(page.querySelector('form')).toBeNull();
      expect(page.querySelector('input')).toBeNull();
      expect(page.textContent).toContain('Locked.');
      expect(page.textContent).toContain('80 kg × 5 · RPE 8');
    });

    it('is locked at exactly the end of the window', async () => {
      await open(logged(logOf({ correctableUntil: NOW.toISOString() })));

      expect(page.querySelector('form')).toBeNull();
      expect(page.textContent).toContain('Locked.');
    });

    it('is still open one second before the end of the window', async () => {
      await open(logged(logOf({ correctableUntil: new Date(NOW.getTime() + 1000).toISOString() })));

      expect(page.querySelector('form')).not.toBeNull();
      expect(page.textContent).not.toContain('Locked.');
    });

    it('shows the locked state when the API closes the window first (409)', async () => {
      await open(logged(logOf()));
      await submit();

      saved('PUT').flush({ title: 'Conflict' }, { status: 409, statusText: 'Conflict' });
      await settle();
      answerSession(logged(logOf({ correctableUntil: new Date(NOW.getTime() - 1).toISOString() })));
      await settle();

      expect(page.textContent).toContain('The 72 hour window to correct this log is closed');
      expect(page.querySelector('form')).toBeNull();
      expect(page.textContent).toContain('Locked.');
    });
  });

  it('says so when the session is not on that day', async () => {
    await open(null);

    expect(page.textContent).toContain('This session was not found.');
  });

  it('says so when the session does not load', async () => {
    harness = await RouterTestingHarness.create();
    await harness.navigateByUrl(`/athlete/sessions/${ID}?on=2026-12-15`, SessionPage);
    await settle();
    http
      .expectOne((r) => r.url === SESSION_URL)
      .flush(null, { status: 500, statusText: 'Server Error' });
    await settle();

    expect((harness.routeNativeElement as HTMLElement).textContent).toContain('did not load');
  });

  it('names a coach’s own exercise, which the shared library does not hold', async () => {
    await open(
      session({
        exercises: [exercise({ exerciseId: OWN, name: 'Tempo Split Squat', sets: 1 })],
      }),
    );

    expect(page.querySelector('h2')!.textContent).toContain('Tempo Split Squat');
    expect(input('Tempo Split Squat set 1 kg')).not.toBeNull();
  });

  it('says an exercise was deleted when the session no longer has its name', async () => {
    await open(
      session({ exercises: [exercise({ exerciseId: OWN, name: null, type: null, sets: 1 })] }),
    );

    expect(input('Deleted exercise set 1 kg')).not.toBeNull();
  });
});

const OWN = 'e1000000-0000-4000-8000-000000000009';
