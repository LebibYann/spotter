import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { Exercise } from '../exercises/exercise-api';
import { ProgramEditor } from './program-editor';
import { PlannedExercise, PlannedSession, ProgramDetail } from './program-api';

const SQUAT: Exercise = { id: 'e1', name: 'Back Squat', type: 'WEIGHTED', shared: true };
const BENCH: Exercise = { id: 'e2', name: 'Bench Press', type: 'WEIGHTED', shared: true };
const ROW: Exercise = { id: 'e3', name: 'Barbell Row', type: 'WEIGHTED', shared: false };

const planned = (exerciseId: string, loadValue = 100): PlannedExercise => ({
  exerciseId,
  sets: 5,
  reps: 5,
  restSeconds: 180,
  loadType: 'KG',
  loadValue,
  note: null,
});

const PROGRAM: ProgramDetail = {
  id: 'p1',
  name: 'Strength block',
  status: 'DRAFT',
  draft: {
    revision: 3,
    weeks: [{ sessions: [{ title: null, note: null, exercises: [planned('e1'), planned('e2', 80)] }] }],
  },
  versions: [],
};

describe('ProgramEditor', () => {
  let http: HttpTestingController;
  let fixture: ComponentFixture<ProgramEditor>;
  let page: HTMLElement;

  beforeEach(() => {
    vi.useFakeTimers();
    TestBed.configureTestingModule({
      imports: [ProgramEditor],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        {
          provide: ActivatedRoute,
          useValue: { snapshot: { paramMap: convertToParamMap({ id: 'p1' }) }, paramMap: of() },
        },
      ],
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

  async function open(program: ProgramDetail = PROGRAM): Promise<void> {
    fixture = TestBed.createComponent(ProgramEditor);
    page = fixture.nativeElement as HTMLElement;
    await vi.advanceTimersByTimeAsync(0);
    http.expectOne({ method: 'GET', url: '/api/v1/programs/p1' }).flush(program);
    await settle();
    http.expectOne((r) => r.url === '/api/v1/exercises').flush([SQUAT, BENCH, ROW]);
    await settle();
  }

  const button = (label: string) =>
    Array.from(page.querySelectorAll('button')).find(
      (b) => b.getAttribute('aria-label') === label || b.textContent?.trim() === label,
    );
  const click = async (label: string) => {
    const target = button(label);
    if (!target) throw new Error(`no button "${label}"`);
    target.click();
    await settle();
  };
  const plannedNames = (session: Element | null) =>
    Array.from(session?.querySelectorAll('.planned .name') ?? []).map((n) => n.textContent?.trim());
  const sessionOf = (week: number, session: number) =>
    page.querySelector(`section[aria-label="Session ${session} of week ${week}"]`);
  const field = (exercise: string, label: string) => {
    const group = page.querySelector(`.planned[aria-label="${exercise}"]`)!;
    const formField = Array.from(group.querySelectorAll('mat-form-field')).find(
      (f) => f.querySelector('mat-label')?.textContent === label,
    );
    return formField!.querySelector('input')!;
  };
  const type = async (input: HTMLInputElement, text: string) => {
    input.value = text;
    input.dispatchEvent(new Event('input'));
    await settle();
  };
  const pick = async (week: number, session: number, option: string) => {
    (sessionOf(week, session)!.querySelector('.add mat-select') as HTMLElement).click();
    await settle();
    Array.from(document.querySelectorAll<HTMLElement>('mat-option'))
      .find((o) => o.textContent?.trim() === option)!
      .click();
    await settle();
  };
  const savedBody = () => {
    const put = http.expectOne({ method: 'PUT', url: '/api/v1/programs/p1/draft' });
    return {
      put,
      body: put.request.body as {
        revision: number;
        weeks: { sessions: PlannedSession[] }[];
      },
    };
  };
  const alert = () => page.querySelector('[role=alert]')?.textContent ?? '';
  const status = () => page.querySelector('[role=status]')?.textContent?.trim() ?? '';

  it('shows the draft with the exercise names from the library', async () => {
    await open();

    expect(page.querySelector('h1')?.textContent).toBe('Strength block');
    expect(plannedNames(sessionOf(1, 1))).toEqual(['Back Squat', 'Bench Press']);
    expect(field('Bench Press', 'Load').value).toBe('80');
    expect(page.querySelector('.versions')?.textContent).toContain('Not published yet.');
  });

  it('edits weeks, sessions and planned exercises, and saves the draft at the revision it read', async () => {
    await open();

    await type(field('Back Squat', 'Sets'), '4');
    await click('Move Bench Press up');
    await click('Add week');
    await click('Add session to week 2');
    await pick(2, 1, 'Barbell Row');
    await click('Add exercise to week 2, session 1');
    await type(field('Barbell Row', 'Load'), '60');
    expect(status()).toBe('');
    expect(page.textContent).toContain('Unsaved changes.');

    await click('Save draft');
    const { put, body } = savedBody();
    expect(body).toEqual({
      revision: 3,
      weeks: [
        {
          sessions: [
            {
              title: null,
              note: null,
              exercises: [planned('e2', 80), { ...planned('e1'), sets: 4 }],
            },
          ],
        },
        {
          sessions: [
            {
              title: null,
              note: null,
              exercises: [
                {
                  exerciseId: 'e3',
                  sets: 3,
                  reps: 5,
                  restSeconds: 120,
                  loadType: 'KG',
                  loadValue: 60,
                  note: null,
                },
              ],
            },
          ],
        },
      ],
    });
    put.flush({ revision: 4, weeks: body.weeks });
    await settle();

    expect(status()).toBe('Draft saved.');
    expect(page.textContent).not.toContain('Unsaved changes.');

    await click('Remove Back Squat');
    await click('Save draft');
    expect(savedBody().body.revision).toBe(4);
  });

  it('edits a session’s title and note and an exercise’s note, as text', async () => {
    await open({
      ...PROGRAM,
      draft: {
        revision: 3,
        weeks: [
          {
            sessions: [
              {
                title: 'Heavy lower',
                note: '<b>Long</b> warm-up today.',
                exercises: [{ ...planned('e1'), note: 'Keep the bar close.' }],
              },
            ],
          },
        ],
      },
    });
    const session = sessionOf(1, 1)!;
    const title = session.querySelector<HTMLInputElement>('.session-notes input')!;
    const [note, cue] = Array.from(session.querySelectorAll<HTMLTextAreaElement>('textarea'));
    expect([title.value, note.value, cue.value]).toEqual([
      'Heavy lower',
      '<b>Long</b> warm-up today.',
      'Keep the bar close.',
    ]);
    expect(session.querySelector('b')).toBeNull();
    expect([title.maxLength, note.maxLength, cue.maxLength]).toEqual([80, 1000, 500]);
    expect(session.textContent).toContain('11 / 80');

    await type(title, 'Heavy lower, knee');
    note.value = '';
    note.dispatchEvent(new Event('input'));
    cue.value = 'Box squat instead.';
    cue.dispatchEvent(new Event('input'));
    await settle();
    await click('Save draft');

    const saved = savedBody().body.weeks[0].sessions[0];
    expect(saved.title).toBe('Heavy lower, knee');
    expect(saved.note).toBe('');
    expect(saved.exercises[0].note).toBe('Box squat instead.');
  });

  it('starts a new session and exercise with no title or note', async () => {
    await open();

    await click('Add week');
    await click('Add session to week 2');
    await pick(2, 1, 'Barbell Row');
    await click('Add exercise to week 2, session 1');
    await click('Save draft');

    const saved = savedBody().body.weeks[1].sessions[0];
    expect([saved.title, saved.note, saved.exercises[0].note]).toEqual([null, null, null]);
  });

  it('marks a note the API finds too long', async () => {
    await open();

    await click('Save draft');
    savedBody().put.flush(
      {
        status: 400,
        errors: [
          { field: 'weeks[0].sessions[0].note', message: 'size must be between 0 and 1000' },
          {
            field: 'weeks[0].sessions[0].exercises[0].note',
            message: 'size must be between 0 and 500',
          },
        ],
      },
      { status: 400, statusText: 'Bad Request' },
    );
    await settle();

    const errors = Array.from(sessionOf(1, 1)!.querySelectorAll('mat-error')).map((e) =>
      e.textContent?.trim(),
    );
    expect(errors).toEqual(['size must be between 0 and 1000', 'size must be between 0 and 500']);
  });

  it('removes a session and a week', async () => {
    await open();

    await click('Add session to week 1');
    await click('Remove week 1, session 1');
    expect(plannedNames(sessionOf(1, 1))).toEqual([]);
    await click('Remove week 1');

    expect(page.textContent).toContain('This program has no week yet.');
    await click('Save draft');
    expect(savedBody().body.weeks).toEqual([]);
  });

  it('keeps the coach’s edits on a stale revision and reloads only when asked', async () => {
    await open();

    await type(field('Back Squat', 'Sets'), '6');
    await click('Save draft');
    savedBody().put.flush(
      { status: 409, detail: 'The draft changed since revision 3. Read it again.' },
      { status: 409, statusText: 'Conflict' },
    );
    await settle();

    expect(alert()).toContain('Your edits were not saved and are still on this page.');
    expect(field('Back Squat', 'Sets').value).toBe('6');
    expect(button('Save draft')!.disabled).toBe(true);
    expect(button('Publish')!.disabled).toBe(true);

    await click('Reload the draft');
    http.expectOne({ method: 'GET', url: '/api/v1/programs/p1' }).flush({
      ...PROGRAM,
      draft: { revision: 5, weeks: [{ sessions: [{ exercises: [planned('e1')] }] }] },
    });
    await settle();

    expect(alert()).toBe('');
    expect(field('Back Squat', 'Sets').value).toBe('5');
    await click('Save draft');
    expect(savedBody().body.revision).toBe(5);
  });

  it('marks the fields the API rejects', async () => {
    await open();

    await click('Save draft');
    savedBody().put.flush(
      {
        status: 400,
        errors: [
          {
            field: 'weeks[0].sessions[0].exercises[1].loadValueInRange',
            message: 'an RPE is at most 10',
          },
          {
            field: 'weeks[0].sessions[0].exercises[0].sets',
            message: 'must be less than or equal to 20',
          },
        ],
      },
      { status: 400, statusText: 'Bad Request' },
    );
    await settle();

    const errors = Array.from(page.querySelectorAll('mat-error')).map((e) => e.textContent?.trim());
    expect(errors).toEqual(['must be less than or equal to 20', 'an RPE is at most 10']);
    expect(alert()).toContain('Some fields are invalid.');
  });

  it('publishes a saved draft and shows the new version number', async () => {
    await open({ ...PROGRAM, versions: [{ number: 1, publishedAt: '2026-12-01T10:00:00Z' }] });

    await click('Publish');
    http
      .expectOne({ method: 'POST', url: '/api/v1/programs/p1/versions' })
      .flush(
        { number: 2, publishedAt: '2026-12-15T10:00:00Z', weeks: PROGRAM.draft.weeks },
        { status: 201, statusText: 'Created' },
      );
    await settle();

    expect(status()).toBe('Published as version 2.');
    const links = Array.from(page.querySelectorAll('.versions a')).map((a) => [
      a.textContent,
      a.getAttribute('href'),
    ]);
    expect(links).toEqual([
      ['Version 1', '/coach/programs/p1/versions/1'],
      ['Version 2', '/coach/programs/p1/versions/2'],
    ]);
  });

  it('does not publish unsaved edits', async () => {
    await open();

    await type(field('Back Squat', 'Reps'), '3');

    expect(button('Publish')!.disabled).toBe(true);
    expect(page.textContent).toContain('Save the draft before publishing.');
  });

  it('says why a publication was refused', async () => {
    await open();

    await click('Publish');
    http
      .expectOne({ method: 'POST', url: '/api/v1/programs/p1/versions' })
      .flush(
        { status: 409, detail: 'This draft is already published as version 1.' },
        { status: 409, statusText: 'Conflict' },
      );
    await settle();

    expect(alert()).toContain('This draft is already published as version 1.');
  });
});
