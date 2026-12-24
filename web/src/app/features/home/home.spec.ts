import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { Session } from '../../core/auth/session';
import { fakeToken } from '../../core/auth/test-tokens';
import { Home } from './home';

describe('Home', () => {
  let http: HttpTestingController;
  let fixture: ComponentFixture<Home>;
  let page: HTMLElement;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [Home],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(Home);
    page = fixture.nativeElement as HTMLElement;
  });

  afterEach(() => {
    http.verify();
    TestBed.inject(Session).end();
  });

  async function settle(): Promise<void> {
    await fixture.whenStable();
    fixture.detectChanges();
  }

  /** Answers what the page asks on load: its health, and whether the demo runs. */
  async function load({
    health,
    demo,
  }: {
    health?: 'up' | 'down' | 'unreachable';
    demo?: boolean;
  }) {
    fixture.detectChanges();
    const healthRequest = http.expectOne('/actuator/health');
    const demoRequest = http.expectOne({ method: 'GET', url: '/api/v1/auth/demo' });
    if (health === 'up') healthRequest.flush({ status: 'UP' });
    if (health === 'down') {
      healthRequest.flush({ status: 'DOWN' }, { status: 503, statusText: 'Service Unavailable' });
    }
    if (health === 'unreachable') healthRequest.error(new ProgressEvent('error'));
    if (demo === true) demoRequest.flush(null, { status: 204, statusText: 'No Content' });
    if (demo === false) demoRequest.flush(null, { status: 404, statusText: 'Not Found' });
    await settle();
  }

  const status = () => page.querySelector('footer .status')?.textContent?.trim();
  const demoButtons = () =>
    Array.from(page.querySelectorAll<HTMLButtonElement>('button')).map((b) =>
      b.textContent?.trim(),
    );
  const links = () => Array.from(page.querySelectorAll('a')).map((a) => a.textContent?.trim());

  describe('the page, whether or not the demo runs', () => {
    it.each([true, false])(
      'says what spotter is and shows the product (demo: %s)',
      async (demo) => {
        await load({ demo });

        expect(page.querySelector('h1')!.textContent).toBe(
          'The program in force, and everything the athlete actually did.',
        );
        const capture = page.querySelector('img')!;
        expect(capture.getAttribute('src')).toBe('images/coach-athlete.webp');
        expect(capture.alt).not.toBe('');
      },
    );
  });

  describe('where the demo runs', () => {
    beforeEach(() => load({ demo: true }));

    it('offers Try as coach and Try as athlete, each saying what it shows', () => {
      expect(demoButtons()).toEqual(['Try as coach', 'Try as athlete']);
      const coach = page.querySelector<HTMLButtonElement>('button')!;
      const described = page.querySelector(`#${coach.getAttribute('aria-describedby')}`)!;
      expect(described.textContent).toBe('Follow three athletes and see who is on track.');
      expect(page.textContent).toContain("Open today's session at the loads worked out for you");
    });

    it('does not ask a visitor to sign in or sign up in the page itself', () => {
      expect(links()).toEqual([]);
    });

    it.each([
      ['Try as coach', '/api/v1/auth/demo/coach', 'COACH', '/coach'],
      ['Try as athlete', '/api/v1/auth/demo/athlete', 'ATHLETE', '/athlete'],
    ] as const)('%s signs in with one click', async (label, url, role, home) => {
      const navigate = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
      Array.from(page.querySelectorAll('button'))
        .find((b) => b.textContent?.trim() === label)!
        .click();
      await settle();
      const token = fakeToken(role);
      http.expectOne({ method: 'POST', url }).flush({ token });
      await settle();

      const session = TestBed.inject(Session);
      expect(session.accessToken()).toBe(token);
      expect(session.demo()).toBe(true);
      expect(navigate).toHaveBeenCalledWith(home);
    });
  });

  describe('where the demo is off', () => {
    beforeEach(() => load({ demo: false }));

    it('has no demo action, and leads to Sign in and Sign up instead', () => {
      expect(demoButtons()).toEqual([]);
      expect(page.textContent).not.toContain('Try as');
      expect(page.textContent).not.toContain('demo');
      expect(links()).toEqual(['Sign in', 'Sign up']);
    });
  });

  it('offers no way in until the API says whether the demo runs', async () => {
    await load({});

    expect(demoButtons()).toEqual([]);
    expect(links()).toEqual([]);
  });

  describe('the API status, a detail in the footer', () => {
    it('says the API is up when its health is UP', async () => {
      await load({ health: 'up', demo: false });
      expect(status()).toBe('The API is up.');
    });

    it('says the API is unreachable when its health is DOWN', async () => {
      await load({ health: 'down', demo: false });
      expect(status()).toBe('The API is unreachable.');
    });

    it('says the API is unreachable when the request fails', async () => {
      await load({ health: 'unreachable', demo: false });
      expect(status()).toBe('The API is unreachable.');
    });

    it('is not what the page leads with', async () => {
      await load({ health: 'up', demo: true });
      expect(page.querySelector('h1')!.textContent).not.toContain('API');
      expect(page.querySelector('.intro')!.textContent).not.toContain('API');
    });
  });
});
