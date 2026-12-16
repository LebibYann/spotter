import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { CoachProfile, Paged } from './coach-api';
import { CoachDirectory } from './coach-directory';
import { FULL, NORA } from './coach-fixtures';

function paged(items: CoachProfile[], page = 0, total = items.length): Paged<CoachProfile> {
  return { items, page, size: 20, total };
}

describe('CoachDirectory', () => {
  let http: HttpTestingController;
  let fixture: ComponentFixture<CoachDirectory>;
  let page: HTMLElement;

  beforeEach(() => {
    vi.useFakeTimers();
    TestBed.configureTestingModule({
      imports: [CoachDirectory],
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

  async function answer(
    query: string,
    body: Paged<CoachProfile> | null,
    pageNumber = 0,
    status = 200,
  ): Promise<void> {
    http
      .expectOne(
        (r) =>
          r.method === 'GET' &&
          r.url === '/api/v1/coaches' &&
          r.params.get('query') === query &&
          r.params.get('page') === String(pageNumber),
      )
      .flush(body, { status, statusText: 'Status' });
    await settle();
  }

  async function open(body: Paged<CoachProfile> | null, status = 200): Promise<void> {
    fixture = TestBed.createComponent(CoachDirectory);
    page = fixture.nativeElement as HTMLElement;
    await vi.advanceTimersByTimeAsync(0);
    await answer('', body, 0, status);
  }

  async function type(text: string): Promise<void> {
    const input = page.querySelector<HTMLInputElement>('input')!;
    input.value = text;
    input.dispatchEvent(new Event('input'));
    await vi.advanceTimersByTimeAsync(300);
    fixture.detectChanges();
  }

  const button = (label: string) =>
    Array.from(page.querySelectorAll('button')).find((b) => b.textContent?.trim() === label)!;

  it('lists coaches, says whether each takes subscriptions, and links to their profile', async () => {
    await open(paged([NORA, FULL]));

    const rows = Array.from(page.querySelectorAll('li.row')).map((row) => ({
      name: row.querySelector('.name')?.textContent?.trim(),
      sports: row.querySelector('.sports')?.textContent?.trim(),
      availability: row.querySelector('.availability')?.textContent?.trim(),
      href: row.querySelector('a')?.getAttribute('href'),
    }));
    expect(rows).toEqual([
      {
        name: 'Nora Strong',
        sports: 'Powerlifting, Weightlifting',
        availability: 'Takes subscriptions',
        href: '/c1',
      },
      {
        name: 'Omar Endurance',
        sports: 'Running',
        availability: 'Not taking subscriptions now',
        href: '/c2',
      },
    ]);
  });

  it('searches by what was typed', async () => {
    await open(paged([NORA, FULL]));

    await type('  power ');
    await answer('power', paged([NORA]));

    expect(page.querySelectorAll('li.row').length).toBe(1);
    expect(page.querySelector('li.row')?.textContent).toContain('Nora Strong');
  });

  it('says so when nobody matches', async () => {
    await open(paged([NORA]));

    await type('swim');
    await answer('swim', paged([]));

    expect(page.querySelector('.empty')?.textContent).toContain('No coach matches “swim”.');
  });

  it('moves between pages', async () => {
    await open(paged([NORA], 0, 21));

    expect(button('Previous').disabled).toBe(true);
    button('Next').click();
    await settle();
    await answer('', paged([FULL], 1, 21), 1);

    expect(page.querySelector('li.row')?.textContent).toContain('Omar Endurance');
    expect(button('Next').disabled).toBe(true);
    button('Previous').click();
    await settle();
    await answer('', paged([NORA], 0, 21), 0);
    expect(page.querySelector('li.row')?.textContent).toContain('Nora Strong');
  });

  it('says so when the directory does not load', async () => {
    await open(null, 500);

    expect(page.querySelector('[role=alert]')?.textContent).toContain('did not load');
  });
});
