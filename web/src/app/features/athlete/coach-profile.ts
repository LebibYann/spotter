import { Component, computed, inject, signal } from '@angular/core';
import { rxResource, toSignal } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { map } from 'rxjs';
import { problemDetail } from '../../core/api/problem-details';
import { CoachApi, Subscription } from './coach-api';

/** A coach's public profile (D29), with the button that asks for a subscription (D30). */
@Component({
  selector: 'app-coach-profile',
  imports: [RouterLink, MatButtonModule],
  templateUrl: './coach-profile.html',
  styleUrl: './coach-profile.scss',
})
export class CoachProfilePage {
  private readonly api = inject(CoachApi);
  protected readonly id = toSignal(
    inject(ActivatedRoute).paramMap.pipe(map((params) => params.get('id') ?? '')),
    { requireSync: true },
  );

  protected readonly coach = rxResource({
    params: () => this.id(),
    stream: ({ params }) => this.api.profile(params),
  });
  private readonly current = rxResource({ stream: () => this.api.current() });

  /** The subscription this page just created: it is newer than what `current` read. */
  private readonly requested = signal<Subscription | null>(null);
  protected readonly sending = signal(false);
  protected readonly failure = signal<string | null>(null);

  private readonly subscription = computed(
    () => this.requested() ?? (this.current.hasValue() ? this.current.value() : null),
  );
  /** The athlete's subscription with this coach, pending or active. */
  protected readonly withThisCoach = computed(() => {
    const found = this.subscription();
    return found?.coachId === this.id() ? found : null;
  });
  /** The active subscription with another coach, which a new one replaces (D30). */
  protected readonly replaced = computed(() => {
    const found = this.subscription();
    return found?.status === 'ACTIVE' && found.coachId !== this.id() ? found : null;
  });

  protected subscribe(): void {
    this.sending.set(true);
    this.failure.set(null);
    this.api.subscribe(this.id()).subscribe({
      next: (subscription) => {
        this.sending.set(false);
        this.requested.set(subscription);
      },
      error: (error: unknown) => {
        this.sending.set(false);
        this.failure.set(problemDetail(error, 'The request was not sent. Try again.'));
      },
    });
  }
}
