import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { App } from './app';
import { Session } from './core/auth/session';
import { fakeToken } from './core/auth/test-tokens';

describe('App toolbar', () => {
  let fixture: ComponentFixture<App>;
  let toolbar: HTMLElement;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [App],
      providers: [provideRouter([{ path: '**', children: [] }]), provideHttpClient(), provideHttpClientTesting()],
    });
    fixture = TestBed.createComponent(App);
    toolbar = (fixture.nativeElement as HTMLElement).querySelector('mat-toolbar')!;
  });

  afterEach(() => TestBed.inject(Session).end());

  const labels = () => Array.from(toolbar.querySelectorAll('a, button')).map((e) => e.textContent?.trim());

  it('offers sign in and sign up to a visitor', () => {
    fixture.detectChanges();

    expect(labels()).toEqual(['spotter', 'Sign in', 'Sign up']);
  });

  it('signs the user out, revokes the refresh cookie and goes to the sign-in page', async () => {
    const session = TestBed.inject(Session);
    session.start(fakeToken('COACH'));
    fixture.detectChanges();
    expect(labels()).toEqual(['spotter', 'Sign out']);

    toolbar.querySelector('button')!.click();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(session.user()).toBeNull();
    TestBed.inject(HttpTestingController).expectOne({ method: 'POST', url: '/api/v1/auth/sign-out' }).flush(null);
    expect(TestBed.inject(Router).url).toBe('/sign-in');
    expect(labels()).toEqual(['spotter', 'Sign in', 'Sign up']);
  });

  it('forgets the unsaved sets of the athlete who signs out, and only theirs', async () => {
    const athlete = 'a1000000-0000-4000-8000-000000000001';
    const other = 'a1000000-0000-4000-8000-000000000002';
    localStorage.setItem(`spotter.draft.${athlete}.s1.1`, '[]');
    localStorage.setItem(`spotter.draft.${other}.s1.1`, '[]');
    TestBed.inject(Session).start(fakeToken('ATHLETE', 900, athlete));
    fixture.detectChanges();

    toolbar.querySelector('button')!.click();
    await fixture.whenStable();

    expect(localStorage.getItem(`spotter.draft.${athlete}.s1.1`)).toBeNull();
    expect(localStorage.getItem(`spotter.draft.${other}.s1.1`)).not.toBeNull();
    TestBed.inject(HttpTestingController).expectOne('/api/v1/auth/sign-out').flush(null);
    localStorage.clear();
  });
});
