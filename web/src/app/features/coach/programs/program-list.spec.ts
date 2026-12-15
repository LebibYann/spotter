import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { ProgramList } from './program-list';
import { ProgramSummary } from './program-api';

const BLOCK: ProgramSummary = {
  id: 'p1',
  name: 'Strength block',
  status: 'PUBLISHED',
  latestVersion: 2,
};
const BASE: ProgramSummary = {
  id: 'p2',
  name: 'Base building',
  status: 'DRAFT',
  latestVersion: null,
};

describe('ProgramList', () => {
  let http: HttpTestingController;
  let fixture: ComponentFixture<ProgramList>;
  let page: HTMLElement;

  beforeEach(() => {
    vi.useFakeTimers();
    TestBed.configureTestingModule({
      imports: [ProgramList],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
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

  async function open(programs: ProgramSummary[] | null, status = 200): Promise<void> {
    fixture = TestBed.createComponent(ProgramList);
    page = fixture.nativeElement as HTMLElement;
    await vi.advanceTimersByTimeAsync(0);
    http
      .expectOne({ method: 'GET', url: '/api/v1/programs' })
      .flush(programs, { status, statusText: 'Status' });
    await settle();
  }

  const button = (label: string) =>
    Array.from(page.querySelectorAll('button')).find((b) => b.textContent?.trim() === label)!;

  it('lists the coach’s programs with their latest version, each linking to its editor', async () => {
    await open([BLOCK, BASE]);

    const rows = Array.from(page.querySelectorAll('li.row')).map((row) => ({
      text: row.textContent?.replace(/\s+/g, ' ').trim(),
      href: row.querySelector('a')?.getAttribute('href'),
    }));
    expect(rows).toEqual([
      { text: 'Strength block Published, version 2', href: '/p1' },
      { text: 'Base building Draft, never published', href: '/p2' },
    ]);
  });

  it('invites the coach to create a first program', async () => {
    await open([]);

    expect(page.querySelector('.empty')?.textContent).toContain('No program yet.');
  });

  it('creates a program and opens it', async () => {
    await open([]);
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);

    button('New program').click();
    await settle();
    const input = page.querySelector<HTMLInputElement>('form input')!;
    input.value = 'Peaking';
    input.dispatchEvent(new Event('input'));
    button('Create program').click();
    await settle();
    const post = http.expectOne({ method: 'POST', url: '/api/v1/programs' });
    expect(post.request.body).toEqual({ name: 'Peaking' });
    post.flush({ id: 'p3' }, { status: 201, statusText: 'Created' });
    await settle();

    expect(navigate).toHaveBeenCalledWith(['/coach/programs', 'p3']);
  });

  it('shows why a name was refused', async () => {
    await open([]);

    button('New program').click();
    await settle();
    button('Create program').click();
    await settle();
    http
      .expectOne({ method: 'POST', url: '/api/v1/programs' })
      .flush(
        { status: 400, errors: [{ field: 'name', message: 'must not be blank' }] },
        { status: 400, statusText: 'Bad Request' },
      );
    await settle();

    expect(page.querySelector('mat-error')?.textContent?.trim()).toBe('must not be blank');
  });

  it('says so when the list does not load', async () => {
    await open(null, 500);

    expect(page.querySelector('[role=alert]')?.textContent).toContain('did not load');
  });
});
