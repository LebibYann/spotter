import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { AthleteLog } from './athlete-log';
import { CoachSession } from './athlete-log-api';
import { coachSession, doneSet, exercise, shortSession } from './test-sessions';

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

  async function create(): Promise<void> {
    fixture = TestBed.createComponent(AthleteLog);
    fixture.componentRef.setInput('athleteId', 'a2');
    page = fixture.nativeElement as HTMLElement;
    await settle();
  }

  async function open(sessions: CoachSession[]): Promise<void> {
    await create();
    // 92 days, the most the API takes, ending a week ahead: a session can be logged early.
    expectSessions('2026-09-23', '2026-12-23').flush({ sessions });
    await settle();
  }

  const text = (el: Element | null) => el?.textContent?.replace(/\s+/g, ' ').trim();
  const button = (label: string) =>
    Array.from(page.querySelectorAll('button')).find((b) => b.textContent?.trim() === label)!;
  const card = (on: string) => page.querySelector(`li[aria-label="Log of ${on}"]`)!;

  it('shows the logged sessions newest first, each with planned beside done', async () => {
    await open([
      shortSession('x0', '2026-12-07'),
      shortSession('x1', '2026-12-14'),
      coachSession('x2', '2026-12-21', [exercise()], false),
    ]);

    expect(
      Array.from(page.querySelectorAll('.log'), (log) => log.getAttribute('aria-label')),
    ).toEqual(['Log of 2026-12-14', 'Log of 2026-12-07']);
    expect(text(card('2026-12-14').querySelector('.planned'))).toBe('Planned 3 × 5 · 112.5 kg');
    expect(card('2026-12-14').querySelectorAll('.set.short')).toHaveLength(1);
  });

  it('says when a log was corrected', async () => {
    const corrected = shortSession('x1', '2026-12-14');
    corrected.log!.correctedAt = '2026-12-15T08:00:00Z';
    await open([corrected]);

    expect(text(card('2026-12-14').querySelector('.when'))).toContain('Corrected');
  });

  it('says so when nothing is logged in the period', async () => {
    await open([coachSession('x2', '2026-12-21', [exercise({ done: [doneSet(1, 1)] })], false)]);

    expect(page.textContent).toContain(
      'No session from your plans was logged from Wed 23 Sep to Wed 23 Dec.',
    );
  });

  it('reads the period before, then comes back', async () => {
    await open([]);
    expect(button('Later').disabled).toBe(true);

    button('Earlier').click();
    await settle();
    expectSessions('2026-06-23', '2026-09-22').flush({
      sessions: [shortSession('x0', '2026-09-01')],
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
    await settle();

    expect(text(page.querySelector('[role=alert]'))).toBe(
      'The logged sessions did not load. Reload the page to try again.',
    );
    expect(page.querySelector('.log')).toBeNull();
  });
});
