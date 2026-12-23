import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { routes } from '../../app.routes';
import { Session } from './session';
import { fakeToken } from './test-tokens';

describe('role routes', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideRouter(routes)] });
  });

  async function visit(url: string): Promise<string> {
    const harness = await RouterTestingHarness.create();
    await harness.navigateByUrl(url);
    return TestBed.inject(Router).url;
  }

  it('lets a coach into the coach pages', async () => {
    TestBed.inject(Session).start(fakeToken('COACH'));

    // The coach's home is the athletes page (#70).
    expect(await visit('/coach')).toBe('/coach/athletes');
  });

  it('sends a signed-out visitor to sign in', async () => {
    expect(await visit('/coach')).toBe('/sign-in');
  });

  it('keeps an athlete out of the coach pages', async () => {
    TestBed.inject(Session).start(fakeToken('ATHLETE'));

    expect(await visit('/coach')).toBe('/sign-in');
  });

  it('sends a coach with an expired token to sign in', async () => {
    TestBed.inject(Session).start(fakeToken('COACH', -60));

    expect(await visit('/coach')).toBe('/sign-in');
  });
});
