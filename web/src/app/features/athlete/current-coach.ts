import { Component, inject, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { RouterLink } from '@angular/router';
import { CoachApi, Subscription } from './coach-api';
import { AppDatePipe } from '../../shared/app-date.pipe';

/** The athlete's current coach, or a way to find one, and the way to end the subscription (D30). */
@Component({
  selector: 'app-current-coach',
  imports: [AppDatePipe, RouterLink, MatButtonModule],
  templateUrl: './current-coach.html',
  styleUrl: './current-coach.scss',
})
export class CurrentCoach {
  private readonly api = inject(CoachApi);

  protected readonly subscription = rxResource({ stream: () => this.api.current() });
  protected readonly confirmingEnd = signal(false);
  protected readonly endFailed = signal(false);

  protected end(subscription: Subscription): void {
    this.api.end(subscription.id).subscribe({
      next: () => this.afterEnd(false),
      error: () => this.afterEnd(true),
    });
  }

  private afterEnd(failed: boolean): void {
    this.confirmingEnd.set(false);
    this.endFailed.set(failed);
    this.subscription.reload();
  }
}
