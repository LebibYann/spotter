import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MaxEntry } from '../../athlete/athlete-api';
import { AthleteMaxes as Maxes } from './athlete-log-api';
import { AthleteMaxes } from './athlete-maxes';

const NAMES = new Map([
  ['e1', 'Back Squat'],
  ['e2', 'Bench Press'],
]);

const max = (exerciseId: string, kg: number, on: string, source: MaxEntry['source']): MaxEntry => ({
  exerciseId,
  kg,
  on,
  source,
});

const MAXES: Maxes = {
  current: [max('e2', 92.5, '2026-12-01', 'ESTIMATED'), max('e1', 145, '2026-12-13', 'TESTED')],
  history: [
    max('e1', 145, '2026-12-13', 'TESTED'),
    max('e2', 92.5, '2026-12-01', 'ESTIMATED'),
    max('e1', 140, '2026-11-16', 'TESTED'),
  ],
};

describe('AthleteMaxes', () => {
  let http: HttpTestingController;
  let fixture: ComponentFixture<AthleteMaxes>;
  let page: HTMLElement;

  beforeEach(() => {
    vi.useFakeTimers({ toFake: ['Date'] });
    vi.setSystemTime(new Date(2026, 11, 16, 12));
    TestBed.configureTestingModule({
      imports: [AthleteMaxes],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    http.verify();
    vi.useRealTimers();
  });

  async function open(answer: Maxes | 'error'): Promise<void> {
    fixture = TestBed.createComponent(AthleteMaxes);
    fixture.componentRef.setInput('athleteId', 'a2');
    fixture.componentRef.setInput('exerciseNames', NAMES);
    page = fixture.nativeElement as HTMLElement;
    fixture.detectChanges();
    const request = http.expectOne('/api/v1/athletes/a2/maxes');
    if (answer === 'error')
      request.flush({ status: 500 }, { status: 500, statusText: 'Server Error' });
    else request.flush(answer);
    await fixture.whenStable();
    fixture.detectChanges();
  }

  const text = (el: Element | null | undefined) => el?.textContent?.replace(/\s+/g, ' ').trim();

  it('shows the current max of each exercise, by name, with where it comes from', async () => {
    await open(MAXES);

    expect(
      Array.from(page.querySelectorAll('.max'), (item) => text(item)?.replace(/ History.*/, '')),
    ).toEqual([
      'Back Squat 145 kg Tested, Sun 13 Dec',
      'Bench Press 92.5 kg Estimated from a set, Tue 1 Dec',
    ]);
  });

  it('keeps the history of an exercise that has one, newest first', async () => {
    await open(MAXES);

    const squat = page.querySelector('.max')!;
    expect(Array.from(squat.querySelectorAll('details li'), (item) => text(item))).toEqual([
      'Sun 13 Dec, 145 kg, Tested',
      'Mon 16 Nov, 140 kg, Tested',
    ]);
    expect(page.querySelectorAll('.max')[1].querySelector('details')).toBeNull();
  });

  it('says so when no max is recorded', async () => {
    await open({ current: [], history: [] });

    expect(text(page.querySelector('.empty'))).toBe('No max recorded yet.');
  });

  it('says what did not load without inventing content', async () => {
    await open('error');

    expect(text(page.querySelector('[role=alert]'))).toBe(
      'The maxes did not load. Reload the page to try again.',
    );
    expect(page.querySelector('.max')).toBeNull();
  });
});
