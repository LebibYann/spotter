import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { MaxEntry } from '../athlete-api';
import { BENCH, SHARED_EXERCISES, SQUAT } from '../test-data';
import { MaxesPage } from './maxes-page';

const MAXES_URL = '/api/v1/athlete/maxes';
const NOW = new Date(2026, 11, 15, 10, 0, 0);

const SQUAT_MAX: MaxEntry = { exerciseId: SQUAT, kg: 140, on: '2026-12-01', source: 'TESTED' };
const BENCH_MAX: MaxEntry = { exerciseId: BENCH, kg: 100, on: '2026-12-10', source: 'ESTIMATED' };

describe('MaxesPage', () => {
  let http: HttpTestingController;
  let harness: RouterTestingHarness;
  let page: HTMLElement;

  beforeEach(() => {
    vi.useFakeTimers({ toFake: ['Date'] });
    vi.setSystemTime(NOW);
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([{ path: 'athlete/maxes', component: MaxesPage }]),
      ],
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    http.verify();
    vi.useRealTimers();
  });

  async function settle(): Promise<void> {
    harness.detectChanges();
    await new Promise((resolve) => setTimeout(resolve, 0));
    harness.detectChanges();
  }

  async function open(maxes: MaxEntry[], url = '/athlete/maxes'): Promise<void> {
    harness = await RouterTestingHarness.create();
    await harness.navigateByUrl(url, MaxesPage);
    await settle();
    http.expectOne((r) => r.method === 'GET' && r.url === MAXES_URL).flush(maxes);
    http.expectOne((r) => r.url === '/api/v1/exercises').flush(SHARED_EXERCISES);
    await settle();
    page = harness.routeNativeElement as HTMLElement;
  }

  const field = (selector: string) =>
    page.querySelector<HTMLInputElement | HTMLSelectElement>(selector)!;
  const fill = (selector: string, value: string) => {
    const element = field(selector);
    element.value = value;
    element.dispatchEvent(new Event(element instanceof HTMLSelectElement ? 'change' : 'input'));
  };
  const submit = async () => {
    page.querySelector('form')!.dispatchEvent(new Event('submit'));
    await settle();
  };
  const button = (label: string) =>
    page.querySelector<HTMLButtonElement>(`button[aria-label="${label}"]`)!;

  it('lists the current max of each exercise with how it was set', async () => {
    await open([SQUAT_MAX, BENCH_MAX]);

    const rows = Array.from(page.querySelectorAll('ul.maxes > li')).map((row) =>
      row.textContent!.replace(/\s+/g, ' '),
    );
    expect(rows[0]).toContain('Back Squat');
    expect(rows[0]).toContain('140 kg');
    expect(rows[0]).toContain('Tested');
    expect(rows[1]).toContain('Bench Press');
    expect(rows[1]).toContain('Estimated from a set');
  });

  it('says so when there is no max yet', async () => {
    await open([]);

    expect(page.textContent).toContain('No max yet.');
  });

  it('records a tested max and shows the new list', async () => {
    await open([SQUAT_MAX]);

    fill('select', BENCH);
    fill('input[type=number]', '102.5');
    fill('input[type=date]', '2026-12-14');
    await submit();

    const request = http.expectOne((r) => r.method === 'POST' && r.url === MAXES_URL);
    expect(request.request.body).toEqual({ exerciseId: BENCH, kg: 102.5, testedOn: '2026-12-14' });
    request.flush(
      { exerciseId: BENCH, kg: 102.5, on: '2026-12-14', source: 'TESTED' },
      { status: 201, statusText: 'Created' },
    );
    await settle();
    http
      .expectOne((r) => r.method === 'GET' && r.url === MAXES_URL)
      .flush([SQUAT_MAX, { ...BENCH_MAX, kg: 102.5, source: 'TESTED' }]);
    await settle();

    expect(page.querySelector('[role=status]')!.textContent).toContain('Your max is recorded.');
    expect(page.textContent).toContain('102.5 kg');
    expect(field('input[type=number]').value).toBe('');
  });

  it('defaults the test day to today', async () => {
    await open([]);

    expect(field('input[type=date]').value).toBe('2026-12-15');
  });

  it('does not send a max without an exercise or a weight', async () => {
    await open([]);

    await submit();

    http.expectNone((r) => r.method === 'POST');
    expect(page.textContent).toContain('Choose an exercise, a max above 0 kg');
  });

  it('shows the API’s message for a field it rejects', async () => {
    await open([]);
    fill('select', SQUAT);
    fill('input[type=number]', '99999');
    await submit();
    // The form's own limit stops it first, so the request is not sent.
    http.expectNone((r) => r.method === 'POST');
    fill('input[type=number]', '100');
    await submit();

    http
      .expectOne((r) => r.method === 'POST')
      .flush(
        { title: 'Bad Request', errors: [{ field: 'kg', message: 'must be greater than 0' }] },
        { status: 400, statusText: 'Bad Request' },
      );
    await settle();

    expect(page.textContent).toContain('must be greater than 0');
  });

  it('shows the history of one exercise, newest first, and hides it again', async () => {
    await open([SQUAT_MAX]);

    button('History of Back Squat').click();
    await settle();
    http
      .expectOne(`${MAXES_URL}/${SQUAT}`)
      .flush([SQUAT_MAX, { exerciseId: SQUAT, kg: 135, on: '2026-11-01', source: 'ESTIMATED' }]);
    await settle();

    const entries = Array.from(page.querySelectorAll('ol.history li')).map((li) =>
      li.textContent!.replace(/\s+/g, ' ').trim(),
    );
    expect(entries).toEqual([
      expect.stringContaining('140 kg · Tested'),
      expect.stringContaining('135 kg · Estimated from a set'),
    ]);

    button('History of Back Squat').click();
    await settle();
    expect(page.querySelector('ol.history')).toBeNull();
  });

  it('offers an exercise the athlete cannot name when it comes from the plan', async () => {
    const unnamed = 'e1000000-0000-4000-8000-000000000009';
    await open([], `/athlete/maxes?exercise=${unnamed}`);

    expect(field('select').value).toBe(unnamed);
  });
});
