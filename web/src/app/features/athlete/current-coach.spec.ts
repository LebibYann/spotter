import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { Subscription } from './coach-api';
import { subscription } from './coach-fixtures';
import { CurrentCoach } from './current-coach';

const ACTIVE = subscription({ status: 'ACTIVE', startedAt: '2026-12-01T10:00:00Z' });

describe('CurrentCoach', () => {
  let http: HttpTestingController;
  let fixture: ComponentFixture<CurrentCoach>;
  let page: HTMLElement;

  beforeEach(() => {
    vi.useFakeTimers();
    TestBed.configureTestingModule({
      imports: [CurrentCoach],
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

  function answerCurrent(current: Subscription | null, status = 200): void {
    const read = http.expectOne({ method: 'GET', url: '/api/v1/athlete/subscription' });
    if (current) read.flush(current);
    else read.flush(null, { status: status === 200 ? 404 : status, statusText: 'Status' });
  }

  async function open(current: Subscription | null, status = 200): Promise<void> {
    fixture = TestBed.createComponent(CurrentCoach);
    page = fixture.nativeElement as HTMLElement;
    await vi.advanceTimersByTimeAsync(0);
    answerCurrent(current, status);
    await settle();
  }

  const button = (label: string) =>
    Array.from(page.querySelectorAll('button')).find((b) => b.textContent?.trim() === label)!;
  const text = () => page.textContent?.replace(/\s+/g, ' ').trim();

  it('prompts an athlete without a coach to find one', async () => {
    await open(null);

    expect(text()).toContain('You have no coach yet.');
    expect(page.querySelector('a')?.getAttribute('href')).toBe('/athlete/coaches');
  });

  it('shows the active coach', async () => {
    await open(ACTIVE);

    expect(text()).toContain('Your coach is Nora Strong');
  });

  it('shows a pending request, and a way to find another coach', async () => {
    await open(subscription({ status: 'PENDING' }));

    expect(text()).toContain('Your request to Nora Strong is pending.');
    expect(page.querySelector('a')?.getAttribute('href')).toBe('/athlete/coaches');
  });

  it('ends the subscription only after the athlete confirms', async () => {
    await open(ACTIVE);

    button('End subscription').click();
    await settle();
    http.expectNone({ method: 'POST', url: '/api/v1/subscriptions/s1/end' });
    expect(text()).toContain('End your subscription with Nora Strong?');

    button('End subscription').click();
    await settle();
    http
      .expectOne({ method: 'POST', url: '/api/v1/subscriptions/s1/end' })
      .flush({ ...ACTIVE, status: 'ENDED', endedAt: '2026-12-15T10:00:00Z' });
    await settle();
    answerCurrent(null);
    await settle();

    expect(text()).toContain('You have no coach yet.');
  });

  it('keeps the coach when the athlete backs out', async () => {
    await open(ACTIVE);

    button('End subscription').click();
    await settle();
    button('Keep coach').click();
    await settle();

    http.expectNone({ method: 'POST', url: '/api/v1/subscriptions/s1/end' });
    expect(text()).toContain('Your coach is Nora Strong');
    expect(button('End subscription')).toBeDefined();
  });

  it('says so when the subscription was already ended', async () => {
    await open(ACTIVE);

    button('End subscription').click();
    await settle();
    button('End subscription').click();
    await settle();
    http
      .expectOne({ method: 'POST', url: '/api/v1/subscriptions/s1/end' })
      .flush({ status: 409 }, { status: 409, statusText: 'Conflict' });
    await settle();
    answerCurrent(null);
    await settle();

    expect(page.querySelector('[role=alert]')?.textContent).toContain('was not ended');
  });

  it('says so when the coach does not load', async () => {
    await open(null, 500);

    expect(page.querySelector('[role=alert]')?.textContent).toContain('did not load');
  });
});
