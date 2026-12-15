import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting, TestRequest } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Exercise } from './exercise-api';
import { ExerciseLibrary } from './exercise-library';

const SQUAT: Exercise = { id: 'e1', name: 'Back Squat', type: 'WEIGHTED', shared: true };
const PLANK: Exercise = { id: 'e2', name: 'Plank', type: 'TIMED', shared: false };

describe('ExerciseLibrary', () => {
  let http: HttpTestingController;
  let fixture: ComponentFixture<ExerciseLibrary>;
  let page: HTMLElement;

  beforeEach(() => {
    vi.useFakeTimers();
    TestBed.configureTestingModule({
      imports: [ExerciseLibrary],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    http.verify();
    vi.useRealTimers();
  });

  async function settle(): Promise<void> {
    await vi.advanceTimersByTimeAsync(300);
    fixture.detectChanges();
    await vi.advanceTimersByTimeAsync(0);
    fixture.detectChanges();
  }

  function expectList(query: string): TestRequest {
    return http.expectOne((r) => r.method === 'GET' && r.url === '/api/v1/exercises' && r.params.get('query') === query);
  }

  async function open(exercises: Exercise[] = [SQUAT, PLANK]): Promise<void> {
    fixture = TestBed.createComponent(ExerciseLibrary);
    page = fixture.nativeElement as HTMLElement;
    await vi.advanceTimersByTimeAsync(0);
    expectList('').flush(exercises);
    await settle();
  }

  const rows = () => Array.from(page.querySelectorAll('li.row'));
  const button = (label: string) =>
    Array.from(page.querySelectorAll('button')).find((b) => b.textContent?.trim() === label || b.getAttribute('aria-label') === label);
  const type = async (selector: string, text: string) => {
    const input = page.querySelector<HTMLInputElement>(selector)!;
    input.value = text;
    input.dispatchEvent(new Event('input'));
    await settle();
  };

  it('lists the shared and the coach’s own exercises, with the shared ones read-only', async () => {
    await open();

    expect(rows().map((r) => r.textContent)).toEqual([
      expect.stringContaining('Back Squat'),
      expect.stringContaining('Plank'),
    ]);
    expect(rows()[0].textContent).toContain('Shared, read-only');
    expect(rows()[0].querySelector('button')).toBeNull();
    expect(button('Edit Plank')).toBeDefined();
    expect(button('Delete Plank')).toBeDefined();
  });

  it('asks the API for what the coach types', async () => {
    await open();

    await type('input[type=search]', ' squat ');
    expectList('squat').flush([SQUAT]);
    await settle();

    expect(rows()).toHaveLength(1);
  });

  it('says so when nothing matches', async () => {
    await open();

    await type('input[type=search]', 'zzz');
    expectList('zzz').flush([]);
    await settle();

    expect(page.querySelector('.empty')?.textContent).toContain('No exercise matches “zzz”.');
  });

  it('creates an exercise and shows the refreshed list', async () => {
    await open([SQUAT]);

    button('New exercise')!.click();
    await settle();
    await type('app-exercise-form input', '  Nordic Curl ');
    (page.querySelector('mat-select') as HTMLElement).click();
    await settle();
    document.querySelectorAll<HTMLElement>('mat-option')[1].click();
    await settle();
    button('Create exercise')!.click();
    await settle();

    const post = http.expectOne({ method: 'POST', url: '/api/v1/exercises' });
    expect(post.request.body).toEqual({ name: '  Nordic Curl ', type: 'BODYWEIGHT' });
    post.flush({ id: 'e3' }, { status: 201, statusText: 'Created' });
    await settle();
    expectList('').flush([SQUAT, { id: 'e3', name: 'Nordic Curl', type: 'BODYWEIGHT', shared: false }]);
    await settle();

    expect(rows()).toHaveLength(2);
    expect(page.querySelector('app-exercise-form')).toBeNull();
  });

  it('marks the fields the API rejects with its messages', async () => {
    await open([SQUAT]);

    button('New exercise')!.click();
    await settle();
    button('Create exercise')!.click();
    await settle();
    http.expectOne({ method: 'POST', url: '/api/v1/exercises' }).flush(
      {
        status: 400,
        errors: [
          { field: 'name', message: 'must not be blank' },
          { field: 'type', message: 'must not be null' },
        ],
      },
      { status: 400, statusText: 'Bad Request' },
    );
    await settle();

    const errors = Array.from(page.querySelectorAll('mat-error')).map((e) => e.textContent?.trim());
    expect(errors).toEqual(['must not be blank', 'must not be null']);
    expect(page.querySelector('app-exercise-form')).not.toBeNull();
  });

  it('renames an exercise', async () => {
    await open();

    button('Edit Plank')!.click();
    await settle();
    expect(page.querySelector<HTMLInputElement>('app-exercise-form input')!.value).toBe('Plank');
    await type('app-exercise-form input', 'Front Plank');
    button('Save changes')!.click();
    await settle();

    const put = http.expectOne({ method: 'PUT', url: '/api/v1/exercises/e2' });
    expect(put.request.body).toEqual({ name: 'Front Plank', type: 'TIMED' });
    put.flush({ ...PLANK, name: 'Front Plank' });
    await settle();
    expectList('').flush([SQUAT, { ...PLANK, name: 'Front Plank' }]);
    await settle();

    expect(rows()[1].textContent).toContain('Front Plank');
  });

  it('deletes an exercise only after the coach confirms', async () => {
    await open();

    button('Delete Plank')!.click();
    await settle();
    http.expectNone({ method: 'DELETE' });
    button('Delete')!.click();
    await settle();
    http.expectOne({ method: 'DELETE', url: '/api/v1/exercises/e2' }).flush(null, { status: 204, statusText: 'No Content' });
    await settle();
    expectList('').flush([SQUAT]);
    await settle();

    expect(rows()).toHaveLength(1);
  });

  it('keeps an exercise the coach decides to keep', async () => {
    await open();

    button('Delete Plank')!.click();
    await settle();
    button('Keep')!.click();
    await settle();

    http.expectNone({ method: 'DELETE' });
    expect(button('Delete Plank')).toBeDefined();
  });

  it('says so when the list does not load', async () => {
    fixture = TestBed.createComponent(ExerciseLibrary);
    page = fixture.nativeElement as HTMLElement;
    await vi.advanceTimersByTimeAsync(0);
    expectList('').flush(null, { status: 500, statusText: 'Server Error' });
    await settle();

    expect(page.querySelector('[role=alert]')?.textContent).toContain('did not load');
  });
});
