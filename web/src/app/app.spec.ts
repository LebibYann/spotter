import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { App } from './app';
import { Session } from './core/auth/session';
import { fakeToken } from './core/auth/test-tokens';

describe('App toolbar', () => {
  let fixture: ComponentFixture<App>;
  let toolbar: HTMLElement;

  beforeEach(() => {
    TestBed.configureTestingModule({ imports: [App], providers: [provideRouter([{ path: '**', children: [] }])] });
    // The token lives in sessionStorage, which other specs may have filled.
    TestBed.inject(Session).end();
    fixture = TestBed.createComponent(App);
    toolbar = (fixture.nativeElement as HTMLElement).querySelector('mat-toolbar')!;
  });

  afterEach(() => TestBed.inject(Session).end());

  const labels = () => Array.from(toolbar.querySelectorAll('a, button')).map((e) => e.textContent?.trim());

  it('offers sign in and sign up to a visitor', () => {
    fixture.detectChanges();

    expect(labels()).toEqual(['spotter', 'Sign in', 'Sign up']);
  });

  it('signs the user out and goes to the sign-in page', async () => {
    const session = TestBed.inject(Session);
    session.start(fakeToken('COACH'));
    fixture.detectChanges();
    expect(labels()).toEqual(['spotter', 'Sign out']);

    toolbar.querySelector('button')!.click();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(session.user()).toBeNull();
    expect(TestBed.inject(Router).url).toBe('/sign-in');
    expect(labels()).toEqual(['spotter', 'Sign in', 'Sign up']);
  });
});
