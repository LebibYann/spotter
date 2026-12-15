import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Home } from './home';

describe('Home', () => {
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [Home],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  async function render(answer: (request: ReturnType<HttpTestingController['expectOne']>) => void) {
    const fixture = TestBed.createComponent(Home);
    answer(http.expectOne('/actuator/health'));
    await fixture.whenStable();
    return (fixture.nativeElement as HTMLElement).querySelector('.status')?.textContent?.trim();
  }

  it('says the API is up when its health is UP', async () => {
    expect(await render((request) => request.flush({ status: 'UP' }))).toBe('The API is up.');
  });

  it('says the API is unreachable when its health is DOWN', async () => {
    const status = await render((request) =>
      request.flush({ status: 'DOWN' }, { status: 503, statusText: 'Service Unavailable' }),
    );
    expect(status).toBe('The API is unreachable.');
  });

  it('says the API is unreachable when the request fails', async () => {
    const status = await render((request) => request.error(new ProgressEvent('error')));
    expect(status).toBe('The API is unreachable.');
  });
});
