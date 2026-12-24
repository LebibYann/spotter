import { inject, Injectable, signal } from '@angular/core';
import { SubscriptionApi } from './athletes/subscription-api';

/**
 * How many subscription requests wait for the coach, for the badge on Athletes. The shell asks when it
 * opens, and the athletes page reports its own count each time it loads, so accepting or declining a
 * request updates the badge with no second request.
 */
@Injectable({ providedIn: 'root' })
export class PendingRequests {
  private readonly subscriptions = inject(SubscriptionApi);
  private readonly pending = signal(0);

  readonly count = this.pending.asReadonly();

  refresh(): void {
    // A badge is not worth an error message: on failure it stays as it was.
    this.subscriptions.list('PENDING').subscribe({
      next: (requests) => this.pending.set(requests.length),
      error: () => undefined,
    });
  }

  set(count: number): void {
    this.pending.set(count);
  }

  clear(): void {
    this.pending.set(0);
  }
}
