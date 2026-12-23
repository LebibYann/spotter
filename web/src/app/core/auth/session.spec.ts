import { TestBed } from '@angular/core/testing';
import { Session } from './session';
import { fakeToken } from './test-tokens';

describe('Session', () => {
  afterEach(() => TestBed.inject(Session).end());

  it('reads the user and role from the token', () => {
    const session = TestBed.inject(Session);
    session.start(fakeToken('COACH', 900, 'coach-1'));

    expect(session.user()).toMatchObject({ id: 'coach-1', role: 'COACH' });
    expect(session.accessToken()).not.toBeNull();
  });

  it('gives no access token once the token has expired', () => {
    const session = TestBed.inject(Session);
    session.start(fakeToken('COACH', -60));

    expect(session.accessToken()).toBeNull();
  });

  it('keeps the token in memory only: a reload starts signed out, until the refresh cookie restores it', () => {
    TestBed.inject(Session).start(fakeToken('ATHLETE'), { demo: true });
    TestBed.resetTestingModule();

    expect(TestBed.inject(Session).user()).toBeNull();
    expect(TestBed.inject(Session).demo()).toBe(false);
    expect(sessionStorage.length).toBe(0);
    expect(localStorage.getItem('spotter.token')).toBeNull();
  });

  it('forgets the user when the session ends', () => {
    const session = TestBed.inject(Session);
    session.start(fakeToken('ADMIN'));
    session.end();

    expect(session.user()).toBeNull();
  });

  it('treats a malformed token as signed out', () => {
    const session = TestBed.inject(Session);
    session.start('not-a-token');

    expect(session.user()).toBeNull();
    expect(session.accessToken()).toBeNull();
  });

  it('remembers a demo sign-in until the session ends or a password sign-in replaces it', () => {
    const session = TestBed.inject(Session);
    session.start(fakeToken('ATHLETE'), { demo: true });
    expect(session.demo()).toBe(true);

    session.start(fakeToken('ATHLETE'));
    expect(session.demo()).toBe(false);

    session.start(fakeToken('ATHLETE'), { demo: true });
    session.end();
    expect(session.demo()).toBe(false);
  });
});
