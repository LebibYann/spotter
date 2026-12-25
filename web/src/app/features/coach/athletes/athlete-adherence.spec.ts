import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { AdherenceReport, AdherenceStatus } from './adherence-api';
import { AthleteAdherenceStrip, cellKind } from './athlete-adherence';

const session = (
  id: string,
  week: number,
  on: string,
  status: AdherenceStatus | null,
  assignmentId = 'as1',
) => ({ plannedSessionId: id, assignmentId, week, on, status });

/** Today is Thu 17 Dec. Week 1 was done, short and missed; week 2 has a missed day, today and a day to come. */
const ON_TRACK_NOT: AdherenceReport = {
  cycles: [
    {
      assignmentId: 'as1',
      done: 2,
      planned: 5,
      weeks: [
        { week: 1, done: 2, planned: 3 },
        { week: 2, done: 0, planned: 2 },
      ],
    },
  ],
  sessions: [
    session('s1', 1, '2026-12-08', 'DONE'),
    session('s2', 1, '2026-12-10', 'SHORT'),
    session('s3', 1, '2026-12-12', 'MISSED'),
    session('s4', 2, '2026-12-15', 'MISSED'),
    session('s5', 2, '2026-12-17', null),
    session('s6', 2, '2026-12-19', null),
  ],
};

describe('cellKind', () => {
  it('takes done, short and missed from the API’s status', () => {
    expect(cellKind({ on: '2026-12-08', status: 'DONE' }, '2026-12-17')).toBe('done');
    expect(cellKind({ on: '2026-12-10', status: 'SHORT' }, '2026-12-17')).toBe('short');
    expect(cellKind({ on: '2026-12-12', status: 'MISSED' }, '2026-12-17')).toBe('missed');
  });

  it('reads a session with no status against today: today, or to come', () => {
    expect(cellKind({ on: '2026-12-17', status: null }, '2026-12-17')).toBe('today');
    expect(cellKind({ on: '2026-12-18', status: null }, '2026-12-17')).toBe('upcoming');
  });

  it('lets a status win over the date: a session done today is done', () => {
    expect(cellKind({ on: '2026-12-17', status: 'DONE' }, '2026-12-17')).toBe('done');
    expect(cellKind({ on: '2026-12-19', status: 'DONE' }, '2026-12-17')).toBe('done');
  });
});

describe('AthleteAdherenceStrip', () => {
  let http: HttpTestingController;
  let fixture: ComponentFixture<AthleteAdherenceStrip>;
  let page: HTMLElement;

  beforeEach(() => {
    // Only the date is faked, so a day reads "Thu 17 Dec" in any year the suite runs.
    vi.useFakeTimers({ toFake: ['Date'] });
    vi.setSystemTime(new Date(2026, 11, 17, 12));
    TestBed.configureTestingModule({
      imports: [AthleteAdherenceStrip],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    http.verify();
    vi.useRealTimers();
  });

  async function open(report: AdherenceReport | 'error'): Promise<void> {
    fixture = TestBed.createComponent(AthleteAdherenceStrip);
    fixture.componentRef.setInput('athleteId', 'a2');
    fixture.componentRef.setInput('today', '2026-12-17');
    fixture.componentRef.setInput(
      'cycleNames',
      new Map([['as1', { program: 'Strength block', from: '2026-12-08' }]]),
    );
    fixture.componentRef.setInput('edited', new Set(['s6']));
    page = fixture.nativeElement as HTMLElement;
    fixture.detectChanges();
    const request = http.expectOne({ method: 'GET', url: '/api/v1/athletes/a2/adherence' });
    if (report === 'error')
      request.flush({ status: 500 }, { status: 500, statusText: 'Server Error' });
    else request.flush(report);
    await fixture.whenStable();
    fixture.detectChanges();
  }

  const text = (el: Element | null | undefined) => el?.textContent?.replace(/\s+/g, ' ').trim();
  const cells = () => Array.from(page.querySelectorAll('.cell'));

  it('shows one cell per planned session, each with its status', async () => {
    await open(ON_TRACK_NOT);

    expect(cells().map((cell) => cell.getAttribute('data-kind'))).toEqual([
      'done',
      'short',
      'missed',
      'missed',
      'today',
      'upcoming',
    ]);
    expect(cells().map((cell) => cell.querySelector('.day')?.textContent)).toEqual([
      'Tue',
      'Thu',
      'Sat',
      'Tue',
      'Thu',
      'Sat',
    ]);
  });

  it('reads without colour: every cell says its status in words, and each status has its own icon', async () => {
    await open(ON_TRACK_NOT);

    expect(cells().map((cell) => text(cell.querySelector('.visually-hidden')))).toEqual([
      'Tue 8 Dec, done',
      'Thu 10 Dec, short',
      'Sat 12 Dec, missed',
      'Tue 15 Dec, missed',
      'Thu 17 Dec, today',
      'Sat 19 Dec, to come, edited by hand',
    ]);
    const icons = (kind: string) =>
      page.querySelector(`.cell[data-kind="${kind}"] svg`)?.innerHTML.replace(/\s+/g, ' ');
    const drawn = ['done', 'short', 'missed', 'today', 'upcoming'].map(icons);
    expect(drawn.every((icon) => icon)).toBe(true);
    expect(new Set(drawn).size).toBe(5);
  });

  it('gives the legend the same words as the cells', async () => {
    await open(ON_TRACK_NOT);

    expect(Array.from(page.querySelectorAll('.legend li'), (item) => text(item))).toEqual([
      'Done',
      'Short',
      'Missed',
      'Today',
      'To come',
      'Edited by hand',
    ]);
  });

  it('says how many sessions are done, and which were not logged, from the API’s numbers', async () => {
    await open(ON_TRACK_NOT);

    expect(text(page.querySelector('h3'))).toBe('Strength block, from Tue 8 Dec');
    expect(text(page.querySelector('.headline'))).toBe(
      '2 of 5 sessions done so far. Not logged: Sat 12 Dec, Tue 15 Dec.',
    );
    expect(Array.from(page.querySelectorAll('.week-head'), (head) => text(head))).toEqual([
      'Week 1 2/3',
      'Week 2 0/2',
    ]);
  });

  it('shows an athlete who is on track with no missed day', async () => {
    await open({
      cycles: [
        { assignmentId: 'as1', done: 2, planned: 2, weeks: [{ week: 1, done: 2, planned: 2 }] },
      ],
      sessions: [
        session('s1', 1, '2026-12-14', 'DONE'),
        session('s2', 1, '2026-12-16', 'DONE'),
        session('s3', 1, '2026-12-19', null),
      ],
    });

    expect(text(page.querySelector('.headline'))).toBe('2 of 2 sessions done so far.');
    expect(page.querySelector('.cell[data-kind="missed"]')).toBeNull();
    expect(page.querySelector('.missed-days')).toBeNull();
  });

  it('says nothing is due yet for a cycle that has not started', async () => {
    await open({ cycles: [], sessions: [session('s1', 1, '2026-12-21', null)] });

    expect(text(page.querySelector('.headline'))).toBe('Nothing is due yet.');
    expect(cells().map((cell) => cell.getAttribute('data-kind'))).toEqual(['upcoming']);
  });

  it('says so when no session is planned', async () => {
    await open({ cycles: [], sessions: [] });

    expect(text(page.querySelector('.empty'))).toBe(
      'No session planned yet. Assign a program from the athletes page.',
    );
    expect(page.querySelector('.legend')).toBeNull();
  });

  it('says so when the adherence does not load, without inventing a strip', async () => {
    await open('error');

    expect(text(page.querySelector('[role=alert]'))).toBe(
      'The adherence did not load. Reload the page to try again.',
    );
    expect(cells()).toEqual([]);
  });

  it('puts the latest cycle first when there are several', async () => {
    await open({
      cycles: [
        { assignmentId: 'as1', done: 1, planned: 1, weeks: [{ week: 1, done: 1, planned: 1 }] },
        { assignmentId: 'as2', done: 0, planned: 1, weeks: [{ week: 1, done: 0, planned: 1 }] },
      ],
      sessions: [
        session('s1', 1, '2026-11-02', 'DONE', 'as1'),
        session('s2', 1, '2026-12-14', 'MISSED', 'as2'),
      ],
    });

    expect(Array.from(page.querySelectorAll('.block h3'), (h) => text(h))).toEqual([
      'Program',
      'Strength block, from Tue 8 Dec',
    ]);
  });
});
