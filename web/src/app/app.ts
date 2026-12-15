import { HttpClient } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { RouterOutlet } from '@angular/router';

export type ApiStatus = 'checking' | 'up' | 'down';

@Component({
  imports: [RouterOutlet],
  selector: 'app-root',
  styleUrl: './app.scss',
  templateUrl: './app.html',
})
export class App {
  protected readonly apiStatus = signal<ApiStatus>('checking');

  constructor() {
    inject(HttpClient)
      .get<{ status: string }>('/actuator/health')
      .subscribe({
        next: (health) => this.apiStatus.set(health.status === 'UP' ? 'up' : 'down'),
        error: () => this.apiStatus.set('down'),
      });
  }
}
