import { formatWeekday } from './dates';
import { AppDatePipe } from './app-date.pipe';

/** Thursday 17 December 2026, 15:00, in the browser's own zone. */
const NOW = new Date(2026, 11, 17, 15, 0);
const pipe = new AppDatePipe();
const at = (year: number, month: number, day: number, hour = 12, minute = 0) =>
  new Date(year, month - 1, day, hour, minute);

describe('AppDatePipe', () => {
  describe('a day', () => {
    it('shows the weekday and no year in the current year', () => {
      expect(pipe.transform('2026-12-17', 'day', NOW)).toBe('Thu 17 Dec');
      expect(pipe.transform('2026-01-05', 'day', NOW)).toBe('Mon 5 Jan');
    });

    it('shows the year and no weekday in any other year', () => {
      expect(pipe.transform('2025-12-17', 'day', NOW)).toBe('17 Dec 2025');
      expect(pipe.transform('2027-01-02', 'day', NOW)).toBe('2 Jan 2027');
    });

    it('is the default style', () => {
      expect(pipe.transform('2026-12-17', undefined, NOW)).toBe('Thu 17 Dec');
    });

    it('reads a calendar day as that day, not shifted by the browser zone', () => {
      expect(pipe.transform('2026-03-01', 'day', NOW)).toBe('Sun 1 Mar');
    });

    it('accepts an instant and a Date', () => {
      expect(pipe.transform(at(2026, 12, 14), 'day', NOW)).toBe('Mon 14 Dec');
      expect(pipe.transform(at(2026, 12, 14).toISOString(), 'day', NOW)).toBe('Mon 14 Dec');
    });
  });

  describe('a moment', () => {
    it('says "yesterday evening" for yesterday from 18:00', () => {
      expect(pipe.transform(at(2026, 12, 16, 18, 0), 'moment', NOW)).toBe('yesterday evening');
      expect(pipe.transform(at(2026, 12, 16, 23, 59), 'moment', NOW)).toBe('yesterday evening');
    });

    it('splits a day into morning, afternoon and evening', () => {
      expect(pipe.transform(at(2026, 12, 16, 7, 30), 'moment', NOW)).toBe('yesterday morning');
      expect(pipe.transform(at(2026, 12, 16, 12, 0), 'moment', NOW)).toBe('yesterday afternoon');
      expect(pipe.transform(at(2026, 12, 16, 17, 59), 'moment', NOW)).toBe('yesterday afternoon');
    });

    it('says "this morning" for earlier today', () => {
      expect(pipe.transform(at(2026, 12, 17, 8, 15), 'moment', NOW)).toBe('this morning');
    });

    it('counts yesterday by calendar day, not by 24 hours', () => {
      const justAfterMidnight = at(2026, 12, 17, 0, 10);
      expect(pipe.transform(at(2026, 12, 16, 23, 50), 'moment', justAfterMidnight)).toBe(
        'yesterday evening',
      );
    });

    it('gives a day and a 24-hour time for anything older', () => {
      expect(pipe.transform(at(2026, 12, 14, 14, 22), 'moment', NOW)).toBe('Mon 14 Dec, 14:22');
      expect(pipe.transform(at(2025, 12, 14, 9, 5), 'moment', NOW)).toBe('14 Dec 2025, 09:05');
    });

    it('gives a day and a time for a moment still to come, such as the end of a window', () => {
      expect(pipe.transform(at(2026, 12, 17, 18, 0), 'moment', NOW)).toBe('Thu 17 Dec, 18:00');
      expect(pipe.transform(at(2026, 12, 18, 9, 0), 'moment', NOW)).toBe('Fri 18 Dec, 09:00');
    });
  });

  it('shows nothing for a missing value', () => {
    expect(pipe.transform(null)).toBe('');
    expect(pipe.transform(undefined, 'moment')).toBe('');
    expect(pipe.transform('')).toBe('');
  });
});

describe('formatWeekday', () => {
  it('names the weekday of a calendar day, in any year', () => {
    expect(formatWeekday('2026-12-17')).toBe('Thu');
    expect(formatWeekday('2025-12-17')).toBe('Wed');
  });
});
