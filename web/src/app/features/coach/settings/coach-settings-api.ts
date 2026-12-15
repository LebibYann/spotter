import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';

/** What the coach's directory entry says about them. The API also returns `id`, `name` and `takesSubscriptions`. */
export interface CoachProfile {
  bio: string;
  sports: string[];
}

/** A null `maxAthletes` means no limit. */
export interface CoachSettings {
  maxAthletes: number | null;
  autoAccept: boolean;
  acceptsSubscriptions: boolean;
  acceptsExternalReviews: boolean;
}

@Injectable({ providedIn: 'root' })
export class CoachSettingsApi {
  private readonly http = inject(HttpClient);

  profile(): Observable<CoachProfile> {
    return this.http.get<CoachProfile>('/api/v1/coach/profile');
  }

  saveProfile(profile: CoachProfile): Observable<CoachProfile> {
    return this.http.put<CoachProfile>('/api/v1/coach/profile', profile);
  }

  settings(): Observable<CoachSettings> {
    return this.http.get<CoachSettings>('/api/v1/coach/settings');
  }

  saveSettings(settings: CoachSettings): Observable<CoachSettings> {
    return this.http.put<CoachSettings>('/api/v1/coach/settings', settings);
  }
}
