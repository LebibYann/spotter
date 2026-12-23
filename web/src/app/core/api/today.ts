import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { map, Observable } from 'rxjs';

const TODAY_URL = '/api/v1/today';

/**
 * The day the API calls today, as `yyyy-MM-dd`. The API counts days in one zone (D44), so the web app
 * asks it instead of reading the browser's date, which may be a day off around midnight.
 */
@Injectable({ providedIn: 'root' })
export class Today {
  private readonly http = inject(HttpClient);

  date(): Observable<string> {
    return this.http.get<{ date: string; zone: string }>(TODAY_URL).pipe(map((body) => body.date));
  }
}
