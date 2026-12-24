import { HttpClient } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { RouterLink } from '@angular/router';
import { AuthApi } from '../sign-in/auth-api';
import { DemoEntry } from '../sign-in/demo-entry';

export type ApiStatus = 'checking' | 'up' | 'down';

/**
 * The public front page: what spotter is, a capture of the real app, and the way in. Where the demo runs
 * (D39) the way in is the demo, one click per role; elsewhere it is Sign in and Sign up. The API status
 * is a detail in the footer.
 */
@Component({
  selector: 'app-home',
  imports: [MatButtonModule, RouterLink, DemoEntry],
  templateUrl: './home.html',
  styleUrl: './home.scss',
})
export class Home {
  protected readonly apiStatus = signal<ApiStatus>('checking');
  /** `undefined` until the API answers, so the page does not offer the wrong way in for a moment. */
  protected readonly demo = toSignal(inject(AuthApi).demoAvailable());

  constructor() {
    inject(HttpClient)
      .get<{ status: string }>('/actuator/health')
      .subscribe({
        next: (health) => this.apiStatus.set(health.status === 'UP' ? 'up' : 'down'),
        error: () => this.apiStatus.set('down'),
      });
  }
}
