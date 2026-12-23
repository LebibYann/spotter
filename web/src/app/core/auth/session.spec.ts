import { TestBed } from '@angular/core/testing';
import { Session } from './session';
import { fakeToken } from './test-tokens';

describe('Session', () => {
  beforeEach(() => sessionStorage.clear());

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

  it('survives a reload of the page within the tab', () => {
    TestBed.inject(Session).start(fakeToken('ATHLETE'));
    TestBed.resetTestingModule();

    expect(TestBed.inject(Session).user()?.role).toBe('ATHLETE');
  });

  it('forgets the user when the session ends', () => {
    const session = TestBed.inject(Session);
    session.start(fakeToken('ADMIN'));
    session.end();

    expect(session.user()).toBeNull();
    expect(sessionStorage.length).toBe(0);
  });

  it('treats a malformed token as signed out', () => {
    const session = TestBed.inject(Session);
    session.start('not-a-token');

    expect(session.user()).toBeNull();
    expect(session.accessToken()).toBeNull();
  });

  it('remembers a demo sign-in across a reload, until the session ends or a password sign-in replaces it', () => {
    TestBed.inject(Session).start(fakeToken('ATHLETE'), { demo: true });
    TestBed.resetTestingModule();
    const session = TestBed.inject(Session);
    expect(session.demo()).toBe(true);

    session.start(fakeToken('ATHLETE'));
    expect(session.demo()).toBe(false);

    session.start(fakeToken('ATHLETE'), { demo: true });
    session.end();
    TestBed.resetTestingModule();
    expect(TestBed.inject(Session).demo()).toBe(false);
  });
});
