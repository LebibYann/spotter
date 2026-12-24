import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { CycleAdherence } from './adherence-api';
import { AthleteAdherence } from './athlete-adherence';

const CYCLES: CycleAdherence[] = [
  {
    assignmentId: 'as1',
    done: 4,
    planned: 7,
    weeks: [
      { week: 1, done: 3, planned: 3 },
      { week: 3, done: 1, planned: 4 },
    ],
  },
  { assignmentId: 'as2', done: 0, planned: 1, weeks: [{ week: 1, done: 0, planned: 1 }] },
];

describe('AthleteAdherence', () => {
  let http: HttpTestingController;
  let fixture: ComponentFixture<AthleteAdherence>;
  let page: HTMLElement;

  beforeEach(() => {
    vi.useFakeTimers();
    vi.setSystemTime(new Date(2026, 11, 16, 12));
    TestBed.configureTestingModule({
      imports: [AthleteAdherence],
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

  async function open(): Promise<void> {
    fixture = TestBed.createComponent(AthleteAdherence);
    fixture.componentRef.setInput('athleteId', 'a2');
    fixture.componentRef.setInput(
      'cycleNames',
      new Map([['as1', { program: 'Strength block', from: '2026-11-02' }]]),
    );
    page = fixture.nativeElement as HTMLElement;
    await settle();
  }

  const request = () => http.expectOne({ method: 'GET', url: '/api/v1/athletes/a2/adherence' });
  const text = (el: Element | null) => el?.textContent?.replace(/\s+/g, ' ').trim();
  const cycles = () =>
    Array.from(page.querySelectorAll('.cycle'), (cycle) => ({
      name: text(cycle.querySelector('h3')),
      total: text(cycle.querySelector('.total')),
      weeks: Array.from(cycle.querySelectorAll('.weeks li'), (week) => text(week)),
    }));

  it('shows sessions done over planned, per cycle and per week', async () => {
    await open();
    request().flush({ cycles: CYCLES });
    await settle();

    expect(cycles()).toEqual([
      {
        name: 'Strength block, from Mon 2 Nov',
        total: 'Sessions done: 4 of 7',
        weeks: ['Week 1: 3 of 3 done', 'Week 3: 1 of 4 done'],
      },
      { name: 'Program', total: 'Sessions done: 0 of 1', weeks: ['Week 1: 0 of 1 done'] },
    ]);
  });

  it('says it is loading until the API answers', async () => {
    await open();

    expect(text(page.querySelector('.empty'))).toBe('Loading the adherence…');

    request().flush({ cycles: [] });
  });

  it('says so when nothing counts yet', async () => {
    await open();
    request().flush({ cycles: [] });
    await settle();

    expect(cycles()).toEqual([]);
    expect(text(page.querySelector('.empty'))).toBe(
      'Nothing to count yet. A session counts once it is due or logged.',
    );
  });

  it('says so when the adherence does not load', async () => {
    await open();
    request().flush({ status: 500 }, { status: 500, statusText: 'Server Error' });
    await settle();

    expect(text(page.querySelector('[role=alert]'))).toBe(
      'The adherence did not load. Reload the page to try again.',
    );
  });
});
