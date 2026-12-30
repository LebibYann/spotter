import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { Version } from './program-api';
import { VersionView } from './version-view';

const VERSION: Version = {
  number: 2,
  publishedAt: '2026-12-15T10:00:00Z',
  weeks: [
    {
      sessions: [
        {
          title: 'Heavy lower',
          note: 'Long warm-up today.',
          exercises: [
            {
              exerciseId: 'e1',
              sets: 5,
              reps: 3,
              restSeconds: 180,
              loadType: 'PERCENT_OF_MAX',
              loadValue: 85,
              note: 'Pause one second at the bottom.',
            },
            {
              exerciseId: 'e2',
              sets: 3,
              reps: 8,
              restSeconds: 90,
              loadType: 'RPE',
              loadValue: 7.5,
              note: null,
            },
          ],
        },
      ],
    },
  ],
};

describe('VersionView', () => {
  it('shows a published version read-only', async () => {
    vi.useFakeTimers();
    TestBed.configureTestingModule({
      imports: [VersionView],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        {
          provide: ActivatedRoute,
          useValue: { paramMap: of(convertToParamMap({ id: 'p1', number: '2' })) },
        },
      ],
    });
    const http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(VersionView);
    const page = fixture.nativeElement as HTMLElement;
    await vi.advanceTimersByTimeAsync(0);
    http.expectOne({ method: 'GET', url: '/api/v1/programs/p1/versions/2' }).flush(VERSION);
    http
      .expectOne((r) => r.url === '/api/v1/exercises')
      .flush([{ id: 'e1', name: 'Back Squat', type: 'WEIGHTED', shared: true }]);
    await vi.advanceTimersByTimeAsync(0);
    fixture.detectChanges();

    expect(page.querySelector('h1')?.textContent).toBe('Version 2');
    expect(
      Array.from(page.querySelectorAll('li')).map((li) =>
        li.textContent?.replace(/\s+/g, ' ').trim(),
      ),
    ).toEqual([
      'Back Squat 5 × 3, 85 % of max, 180 s rest Pause one second at the bottom.',
      'Unknown exercise 3 × 8, 7.5 RPE, 90 s rest',
    ]);
    expect(page.querySelector('h3')?.textContent).toBe('Session 1: Heavy lower');
    expect(page.querySelector('.coach-note')?.textContent).toBe('Long warm-up today.');
    expect(page.querySelectorAll('input, button, select')).toHaveLength(0);
    http.verify();
    vi.useRealTimers();
  });
});
