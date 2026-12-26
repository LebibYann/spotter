import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MarkedExercise } from './athlete-log-api';
import { LoggedSession } from './logged-session';
import { coachSession, doneSet, exercise, PULL, shortSession } from './test-sessions';

describe('LoggedSession', () => {
  let fixture: ComponentFixture<LoggedSession>;
  let page: HTMLElement;

  function show(exercises: MarkedExercise[] | null = null): void {
    fixture = TestBed.createComponent(LoggedSession);
    fixture.componentRef.setInput(
      'session',
      exercises ? coachSession('x1', '2026-12-10', exercises) : shortSession(),
    );
    fixture.detectChanges();
    page = fixture.nativeElement as HTMLElement;
  }

  const text = (el: Element | null | undefined) => el?.textContent?.replace(/\s+/g, ' ').trim();
  /** What a sighted user reads: the words kept for a screen reader are left out. */
  const seen = (el: Element) => {
    const copy = el.cloneNode(true) as Element;
    copy.querySelectorAll('.visually-hidden').forEach((hidden) => hidden.remove());
    return text(copy);
  };
  const rows = () => Array.from(page.querySelectorAll('.row'));
  const sets = (row: Element) => Array.from(row.querySelectorAll('.set'), (set) => seen(set));

  it('shows what was planned beside what was done, exercise by exercise', () => {
    show();

    expect(rows().map((row) => text(row.querySelector('.name')))).toEqual([
      'Back Squat',
      'Overhead Press',
      'Pull-Up',
    ]);
    expect(rows().map((row) => text(row.querySelector('.planned')))).toEqual([
      'Planned 3 × 5 · 112.5 kg',
      'Planned 4 × 6 · 49 kg',
      'Planned 3 × 8 · RPE 8',
    ]);
    expect(sets(rows()[0])).toEqual(['112.5 kg × 5 @8', '112.5 kg × 5 @8', '112.5 kg × 5 @8']);
  });

  it('marks the short set and says why, from the API’s marks', () => {
    show();

    const press = rows()[1];
    expect(press.querySelectorAll('.set.short')).toHaveLength(1);
    expect(seen(press.querySelector('.set.short')!)).toBe('50 kg × 4 @9');
    expect(text(press.querySelector('.set.short'))).toContain(', short: reps missing');
    expect(text(press.querySelector('.shortfall'))).toBe('Short: reps missing');
    // The shortfall is an icon and words as well as a colour.
    expect(press.querySelector('.set.short svg')).not.toBeNull();
    expect(rows()[0].querySelector('.shortfall, .short')).toBeNull();
  });

  it('reads a bodyweight set with no load as BW, never 0 kg', () => {
    show();

    expect(sets(rows()[2])).toEqual(['BW × 8 @8', 'BW × 8 @8', 'BW × 8 @8']);
    expect(seen(rows()[2])).not.toMatch(/(^|\s)0 kg/);
  });

  it('adds the load to a weighted bodyweight set', () => {
    show([
      exercise({
        exerciseId: PULL,
        name: 'Pull-Up',
        type: 'BODYWEIGHT',
        loadType: 'KG',
        loadValue: 10,
        target: { kind: 'KG', value: 10 },
        done: [doneSet(10, 6)],
      }),
    ]);

    expect(text(rows()[0].querySelector('.planned'))).toBe('Planned 3 × 5 · BW + 10 kg');
    expect(sets(rows()[0])).toEqual(['BW + 10 kg × 6 @8']);
  });

  it('plans a bodyweight exercise with no added load as BW', () => {
    show([
      exercise({
        type: 'BODYWEIGHT',
        loadType: 'KG',
        loadValue: 0.01,
        target: { kind: 'KG', value: 0.01 },
        done: [doneSet(0, 8)],
      }),
    ]);

    expect(text(rows()[0].querySelector('.planned'))).toBe('Planned 3 × 5 · BW');
  });

  it('never invents a load the API did not compute', () => {
    show([
      exercise({ target: { kind: 'NO_MAX', value: null }, done: [doneSet(100, 5)] }),
      exercise({ target: { kind: 'NOT_RECORDED', value: null }, done: [doneSet(100, 5)] }),
    ]);

    expect(rows().map((row) => text(row.querySelector('.planned')))).toEqual([
      'Planned 3 × 5 · 75 % of max, no max yet',
      'Planned 3 × 5 · 75 % of max, target not recorded',
    ]);
  });

  it('says so when an exercise has no set logged, and that it fell short', () => {
    show([exercise({ done: [], marks: ['REPS_MISSING'] })]);

    expect(text(rows()[0].querySelector('.none'))).toBe('No set logged');
    expect(text(rows()[0].querySelector('.shortfall'))).toBe('Short: reps missing');
  });

  it('lists every way an exercise fell short', () => {
    show([
      exercise({
        done: [doneSet(110, 4, ['LOAD_BELOW_TARGET', 'REPS_MISSING'])],
        marks: ['LOAD_BELOW_TARGET', 'REPS_MISSING', 'RPE_ABOVE_PLAN'],
      }),
    ]);

    expect(text(rows()[0].querySelector('.shortfall'))).toBe(
      'Short: load below target, reps missing, RPE above plan',
    );
  });

  it('shows a set with no RPE without one', () => {
    show([exercise({ done: [doneSet(112.5, 5, [], null)] })]);

    expect(sets(rows()[0])).toEqual(['112.5 kg × 5']);
  });
});
