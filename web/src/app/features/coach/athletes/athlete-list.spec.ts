import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { ProgramSummary } from '../programs/program-api';
import { AthleteList } from './athlete-list';
import { Subscription } from './subscription-api';

const subscription = (
  id: string,
  athleteId: string,
  athleteName: string,
  status: Subscription['status'],
): Subscription => ({
  id,
  coachId: 'c1',
  coachName: 'Coach',
  athleteId,
  athleteName,
  status,
  requestedAt: '2026-12-01T10:00:00Z',
  startedAt: status === 'ACTIVE' ? '2026-12-02T10:00:00Z' : null,
  declinedAt: null,
  endedAt: null,
});

const ASK = subscription('s1', 'a1', 'Ada Pending', 'PENDING');
const MARC = subscription('s2', 'a2', 'Marc Active', 'ACTIVE');
const INES = subscription('s3', 'a3', 'Ines Active', 'ACTIVE');

const BLOCK: ProgramSummary = {
  id: 'p1',
  name: 'Strength block',
  status: 'PUBLISHED',
  latestVersion: 2,
};
const DRAFT: ProgramSummary = {
  id: 'p2',
  name: 'Unpublished idea',
  status: 'DRAFT',
  latestVersion: null,
};

describe('AthleteList', () => {
  let http: HttpTestingController;
  let fixture: ComponentFixture<AthleteList>;
  let page: HTMLElement;

  beforeEach(() => {
    vi.useFakeTimers();
    TestBed.configureTestingModule({
      imports: [AthleteList],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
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

  function answerRoster(pending: Subscription[], active: Subscription[]): void {
    http
      .expectOne(
        (r) => r.url === '/api/v1/coach/subscriptions' && r.params.get('status') === 'PENDING',
      )
      .flush(pending);
    http
      .expectOne(
        (r) => r.url === '/api/v1/coach/subscriptions' && r.params.get('status') === 'ACTIVE',
      )
      .flush(active);
  }

  async function open(pending: Subscription[], active: Subscription[]): Promise<void> {
    fixture = TestBed.createComponent(AthleteList);
    page = fixture.nativeElement as HTMLElement;
    await vi.advanceTimersByTimeAsync(0);
    answerRoster(pending, active);
    http.expectOne({ method: 'GET', url: '/api/v1/programs' }).flush([BLOCK, DRAFT]);
    await settle();
  }

  const button = (label: string) =>
    Array.from(page.querySelectorAll('button')).find(
      (b) => b.getAttribute('aria-label') === label || b.textContent?.trim() === label,
    )!;

  const text = (el: Element | null) => el?.textContent?.replace(/\s+/g, ' ').trim();

  it('lists pending requests and active athletes, each athlete linking to their page', async () => {
    await open([ASK], [MARC, INES]);

    expect(text(page.querySelector('[aria-label="Pending requests"] li'))).toContain('Ada Pending');
    const links = Array.from(page.querySelectorAll('[aria-label="Active athletes"] a')).map(
      (a) => ({
        name: text(a),
        href: a.getAttribute('href'),
      }),
    );
    expect(links).toEqual([
      { name: 'Marc Active', href: '/a2' },
      { name: 'Ines Active', href: '/a3' },
    ]);
  });

  it('says so when there is no request and no athlete', async () => {
    await open([], []);

    expect(page.textContent).toContain('No pending request.');
    expect(page.textContent).toContain('No athlete yet.');
  });

  it('accepts a request and shows the athlete among the active ones', async () => {
    await open([ASK], []);

    button('Accept Ada Pending').click();
    await settle();
    http
      .expectOne({ method: 'POST', url: '/api/v1/coach/subscriptions/s1/accept' })
      .flush({ ...ASK, status: 'ACTIVE' });
    await settle();
    answerRoster([], [{ ...ASK, status: 'ACTIVE', startedAt: '2026-12-15T10:00:00Z' }]);
    await settle();

    expect(page.textContent).toContain('No pending request.');
    expect(text(page.querySelector('[aria-label="Active athletes"] a'))).toBe('Ada Pending');
  });

  it('declines a request', async () => {
    await open([ASK], []);

    button('Decline Ada Pending').click();
    await settle();
    http
      .expectOne({ method: 'POST', url: '/api/v1/coach/subscriptions/s1/decline' })
      .flush({ ...ASK, status: 'DECLINED' });
    await settle();
    answerRoster([], []);
    await settle();

    expect(page.textContent).toContain('No pending request.');
  });

  it('tells the coach why an accept was refused', async () => {
    await open([ASK], []);

    button('Accept Ada Pending').click();
    await settle();
    http
      .expectOne({ method: 'POST', url: '/api/v1/coach/subscriptions/s1/accept' })
      .flush(
        { status: 409, detail: 'You already coach your maximum of 1 athletes.' },
        { status: 409, statusText: 'Conflict' },
      );
    await settle();
    answerRoster([ASK], []);
    await settle();

    expect(page.querySelector('[role=alert]')?.textContent).toContain('your maximum of 1 athletes');
  });

  it('offers only published programs, and assigns one to the chosen athletes from a start date', async () => {
    await open([], [MARC, INES]);

    page.querySelector<HTMLElement>('mat-select')!.click();
    await settle();
    const options = Array.from(document.querySelectorAll<HTMLElement>('mat-option'));
    expect(options.map((o) => text(o))).toEqual(['Strength block (version 2)']);
    options[0].click();
    await settle();
    page.querySelectorAll<HTMLInputElement>('mat-checkbox input')[1].click();
    const date = page.querySelector<HTMLInputElement>('input[type=date]')!;
    date.value = '2027-01-04';
    date.dispatchEvent(new Event('input'));
    await settle();
    button('Assign program').click();
    await settle();

    const post = http.expectOne({ method: 'POST', url: '/api/v1/programs/p1/assignments' });
    expect(post.request.body).toEqual({ athleteIds: ['a3'], startOn: '2027-01-04' });
    post.flush(
      {
        assignments: [
          { id: 'x', athleteId: 'a3', programId: 'p1', version: 2, startOn: '2027-01-04' },
        ],
      },
      { status: 201, statusText: 'Created' },
    );
    await settle();

    expect(page.querySelector('[role=status]')?.textContent).toContain('Assigned to 1 athlete.');
  });

  it('does not send an assignment without a program, an athlete and a date', async () => {
    await open([], [MARC]);

    expect(button('Assign program').disabled).toBe(true);
  });

  it('shows why an assignment was refused', async () => {
    await open([], [MARC]);

    page.querySelector<HTMLElement>('mat-select')!.click();
    await settle();
    document.querySelector<HTMLElement>('mat-option')!.click();
    await settle();
    page.querySelector<HTMLInputElement>('mat-checkbox input')!.click();
    const date = page.querySelector<HTMLInputElement>('input[type=date]')!;
    date.value = '2027-01-04';
    date.dispatchEvent(new Event('input'));
    await settle();
    button('Assign program').click();
    await settle();
    http
      .expectOne({ method: 'POST', url: '/api/v1/programs/p1/assignments' })
      .flush(
        {
          status: 409,
          detail: 'Another assignment for one of these athletes finished first. Try again.',
        },
        { status: 409, statusText: 'Conflict' },
      );
    await settle();

    expect(page.querySelector('[role=alert]')?.textContent).toContain('finished first');
  });

  it('says so when the athletes do not load', async () => {
    fixture = TestBed.createComponent(AthleteList);
    page = fixture.nativeElement as HTMLElement;
    await vi.advanceTimersByTimeAsync(0);
    http
      .match((r) => r.url === '/api/v1/coach/subscriptions')[0]
      .flush(null, { status: 500, statusText: 'Error' });
    http.expectOne({ method: 'GET', url: '/api/v1/programs' }).flush([]);
    await settle();

    expect(page.querySelector('[role=alert]')?.textContent).toContain('did not load');
  });
});
