import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { CoachSettings } from './coach-settings';
import { CoachSettings as Settings } from './coach-settings-api';

const PROFILE = {
  id: 'c1',
  name: 'Coach',
  bio: 'Strength coach.',
  sports: ['Powerlifting', 'Rowing'],
  takesSubscriptions: true,
};
const SETTINGS: Settings = {
  maxAthletes: 12,
  autoAccept: false,
  acceptsSubscriptions: true,
  acceptsExternalReviews: false,
};

describe('CoachSettings', () => {
  let http: HttpTestingController;
  let fixture: ComponentFixture<CoachSettings>;
  let page: HTMLElement;

  beforeEach(() => {
    vi.useFakeTimers();
    TestBed.configureTestingModule({
      imports: [CoachSettings],
      providers: [provideHttpClient(), provideHttpClientTesting()],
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

  async function open(): Promise<void> {
    fixture = TestBed.createComponent(CoachSettings);
    page = fixture.nativeElement as HTMLElement;
    await vi.advanceTimersByTimeAsync(0);
    http.expectOne({ method: 'GET', url: '/api/v1/coach/profile' }).flush(PROFILE);
    http.expectOne({ method: 'GET', url: '/api/v1/coach/settings' }).flush(SETTINGS);
    await settle();
  }

  const button = (label: string) =>
    Array.from(page.querySelectorAll('button')).find((b) => b.textContent?.trim() === label)!;
  const field = (label: string) =>
    Array.from(page.querySelectorAll('mat-form-field'))
      .find((f) => f.querySelector('mat-label')?.textContent?.trim() === label)!
      .querySelector<HTMLInputElement | HTMLTextAreaElement>('input, textarea')!;
  const type = (el: HTMLInputElement | HTMLTextAreaElement, value: string) => {
    el.value = value;
    el.dispatchEvent(new Event('input'));
  };

  it('shows the profile and the settings the API holds', async () => {
    await open();

    expect(field('Bio').value).toBe('Strength coach.');
    expect(field('Sports').value).toBe('Powerlifting, Rowing');
    expect(field('Maximum number of athletes').value).toBe('12');
    expect(page.querySelectorAll<HTMLInputElement>('mat-checkbox input').length).toBe(3);
    expect(
      Array.from(page.querySelectorAll<HTMLInputElement>('mat-checkbox input')).map(
        (c) => c.checked,
      ),
    ).toEqual([true, false, false]);
  });

  it('saves the bio and the sports as a list', async () => {
    await open();

    type(field('Bio'), 'Coach of lifters.');
    type(field('Sports'), ' Powerlifting ,, Weightlifting ');
    button('Save profile').click();
    await settle();
    const put = http.expectOne({ method: 'PUT', url: '/api/v1/coach/profile' });
    expect(put.request.body).toEqual({
      bio: 'Coach of lifters.',
      sports: ['Powerlifting', 'Weightlifting'],
    });
    put.flush({ ...PROFILE, bio: 'Coach of lifters.' });
    await settle();

    expect(page.querySelector('[role=status]')?.textContent).toContain('Profile saved.');
  });

  it('saves the settings, and an empty maximum means no limit', async () => {
    await open();

    type(field('Maximum number of athletes'), '');
    page.querySelectorAll<HTMLInputElement>('mat-checkbox input')[1].click();
    button('Save settings').click();
    await settle();
    const put = http.expectOne({ method: 'PUT', url: '/api/v1/coach/settings' });
    expect(put.request.body).toEqual({
      maxAthletes: null,
      autoAccept: true,
      acceptsSubscriptions: true,
      acceptsExternalReviews: false,
    });
    put.flush({ ...put.request.body });
    await settle();

    expect(page.querySelector('[role=status]')?.textContent).toContain('Settings saved.');
  });

  it('shows which field the API refused', async () => {
    await open();

    type(field('Maximum number of athletes'), '0');
    button('Save settings').click();
    await settle();
    http
      .expectOne({ method: 'PUT', url: '/api/v1/coach/settings' })
      .flush(
        {
          status: 400,
          errors: [{ field: 'maxAthletes', message: 'must be greater than or equal to 1' }],
        },
        { status: 400, statusText: 'Bad Request' },
      );
    await settle();

    expect(page.querySelector('mat-error')?.textContent?.trim()).toBe(
      'must be greater than or equal to 1',
    );
  });

  it('puts an invalid sport under the sports field', async () => {
    await open();

    button('Save profile').click();
    await settle();
    http
      .expectOne({ method: 'PUT', url: '/api/v1/coach/profile' })
      .flush(
        { status: 400, errors: [{ field: 'sports[1]', message: 'size must be between 0 and 50' }] },
        { status: 400, statusText: 'Bad Request' },
      );
    await settle();

    expect(page.querySelector('mat-error')?.textContent?.trim()).toBe(
      'size must be between 0 and 50',
    );
  });

  it('says so when the settings do not load', async () => {
    fixture = TestBed.createComponent(CoachSettings);
    page = fixture.nativeElement as HTMLElement;
    await vi.advanceTimersByTimeAsync(0);
    http.expectOne({ method: 'GET', url: '/api/v1/coach/settings' }).flush(SETTINGS);
    http
      .expectOne({ method: 'GET', url: '/api/v1/coach/profile' })
      .flush(null, { status: 500, statusText: 'Error' });
    await settle();

    expect(page.querySelector('[role=alert]')?.textContent).toContain('did not load');
  });
});
