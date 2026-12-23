import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { CoachProfile, Subscription } from './coach-api';
import { CoachProfilePage } from './coach-profile';
import { FULL, NORA, subscription } from './coach-fixtures';

describe('CoachProfilePage', () => {
  let http: HttpTestingController;
  let fixture: ComponentFixture<CoachProfilePage>;
  let page: HTMLElement;

  beforeEach(() => {
    vi.useFakeTimers();
    TestBed.configureTestingModule({
      imports: [CoachProfilePage],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        {
          provide: ActivatedRoute,
          useValue: { paramMap: of(convertToParamMap({ id: 'c1' })) },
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

  /** `current` is what GET /athlete/subscription answers: a subscription, or null for 404. */
  async function open(coach: CoachProfile, current: Subscription | null): Promise<void> {
    fixture = TestBed.createComponent(CoachProfilePage);
    page = fixture.nativeElement as HTMLElement;
    await vi.advanceTimersByTimeAsync(0);
    http.expectOne({ method: 'GET', url: '/api/v1/coaches/c1' }).flush(coach);
    const read = http.expectOne({ method: 'GET', url: '/api/v1/athlete/subscription' });
    if (current) read.flush(current);
    else read.flush(null, { status: 404, statusText: 'Not Found' });
    await settle();
  }

  const button = (label: string) =>
    Array.from(page.querySelectorAll('button')).find((b) => b.textContent?.trim() === label)!;
  const state = () => page.querySelector('.request')?.textContent?.replace(/\s+/g, ' ').trim();

  async function subscribe(): Promise<ReturnType<HttpTestingController['expectOne']>> {
    button('Subscribe').click();
    await settle();
    return http.expectOne({ method: 'POST', url: '/api/v1/coaches/c1/subscriptions' });
  }

  it('shows the profile with a Subscribe button', async () => {
    await open(NORA, null);

    expect(page.querySelector('h1')?.textContent).toBe('Nora Strong');
    expect(page.textContent).toContain('Powerlifting, Weightlifting');
    expect(page.textContent).toContain('Powerlifting for 12 years.');
    expect(button('Subscribe').disabled).toBe(false);
  });

  it('shows a request as pending once it is sent', async () => {
    await open(NORA, null);

    (await subscribe()).flush(subscription({ status: 'PENDING' }), {
      status: 201,
      statusText: 'Created',
    });
    await settle();

    expect(state()).toBe('Your request is pending. Nora Strong has not answered yet.');
    expect(page.querySelector('button')).toBeNull();
  });

  it('shows a request the coach accepted at once as active', async () => {
    await open(NORA, null);

    (await subscribe()).flush(
      subscription({ status: 'ACTIVE', startedAt: '2026-12-15T10:00:00Z' }),
      { status: 201, statusText: 'Created' },
    );
    await settle();

    expect(state()).toBe('You are coached by Nora Strong.');
  });

  it('shows an existing pending request or active subscription without asking again', async () => {
    await open(NORA, subscription({ status: 'PENDING' }));

    expect(state()).toContain('Your request is pending.');
    expect(page.querySelector('button')).toBeNull();
  });

  it('offers no request to a coach who takes none, and says why', async () => {
    await open({ ...FULL, id: 'c1' }, null);

    expect(button('Subscribe').disabled).toBe(true);
    expect(state()).toContain('Omar Endurance is not taking subscriptions now.');
  });

  it('warns that an active subscription with another coach ends when this one starts', async () => {
    await open(
      NORA,
      subscription({ id: 's9', coachId: 'c9', coachName: 'Ines Other', status: 'ACTIVE' }),
    );

    expect(state()).toContain('your subscription with Ines Other ends');
    expect(button('Subscribe').disabled).toBe(false);
  });

  it('shows why the coach refused the request', async () => {
    await open(NORA, null);

    (await subscribe()).flush(
      { status: 409, detail: 'This coach takes no new athletes.' },
      { status: 409, statusText: 'Conflict' },
    );
    await settle();

    expect(page.querySelector('[role=alert]')?.textContent).toBe(
      'This coach takes no new athletes.',
    );
    expect(button('Subscribe').disabled).toBe(false);
  });

  it('says so when the coach is not found', async () => {
    fixture = TestBed.createComponent(CoachProfilePage);
    page = fixture.nativeElement as HTMLElement;
    await vi.advanceTimersByTimeAsync(0);
    http
      .expectOne({ method: 'GET', url: '/api/v1/coaches/c1' })
      .flush(null, { status: 404, statusText: 'Not Found' });
    http.expectOne({ method: 'GET', url: '/api/v1/athlete/subscription' }).flush(null, {
      status: 404,
      statusText: 'Not Found',
    });
    await settle();

    expect(page.querySelector('[role=alert]')?.textContent).toContain('not found');
  });
});
