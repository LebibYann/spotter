import { HttpErrorResponse } from '@angular/common/http';
import { Component, computed, inject, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { ReactiveFormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { map } from 'rxjs';
import { AthleteSession, SessionApi } from '../athlete-api';
import { exerciseLabel, ExerciseNames } from '../exercise-names';
import { dayLabel, describeTarget, instantLabel, isoDate, statusOf } from '../session-view';
import { VersionBadge } from '../version-badge';
import { ExerciseDraft, LIMITS, toLoggedSets, draftOf, touchAll } from './log-form';

/**
 * One session: log it, correct the log while the 72 h window is open (R6), or read it once locked.
 * The API decides every window and every limit; this page shows what it answers.
 */
@Component({
  selector: 'app-session-page',
  imports: [MatButtonModule, ReactiveFormsModule, RouterLink, VersionBadge],
  templateUrl: './session-page.html',
  styleUrl: './session-page.scss',
})
export class SessionPage {
  private readonly api = inject(SessionApi);
  private readonly route = inject(ActivatedRoute);
  private readonly exerciseNames = inject(ExerciseNames);

  protected readonly limits = LIMITS;
  protected readonly describeTarget = describeTarget;
  protected readonly dayLabel = dayLabel;
  protected readonly instantLabel = instantLabel;
  protected readonly label = exerciseLabel;

  private readonly id = this.route.snapshot.paramMap.get('id') ?? '';
  /** The day the session is planned for, which the router query names, to ask for that one day. */
  private readonly on = this.route.snapshot.queryParamMap.get('on') ?? isoDate(new Date());

  protected readonly saving = signal(false);
  protected readonly notice = signal<string | null>(null);
  protected readonly failure = signal<string | null>(null);
  protected readonly invalid = signal(false);

  protected readonly loaded = rxResource({
    stream: () =>
      this.api
        .sessions(this.on, this.on)
        .pipe(map((sessions) => sessions.find((s) => s.id === this.id) ?? null)),
  });
  protected readonly names = rxResource({ stream: () => this.exerciseNames.load() });

  protected readonly session = computed<AthleteSession | null>(() => this.loaded.value() ?? null);
  protected readonly status = computed(() => {
    const session = this.session();
    return session ? statusOf(session) : null;
  });
  /** The sets being edited. They are rebuilt from the session each time it loads. */
  protected readonly draft = computed<ExerciseDraft[]>(() => {
    const session = this.session();
    return session && this.status() !== 'LOCKED' ? draftOf(session) : [];
  });

  protected save(event: Event): void {
    // The sets are several form groups, not one, so no form directive stops the browser's own submit.
    event.preventDefault();
    const session = this.session();
    if (!session || this.saving()) return;
    const sets = toLoggedSets(this.draft());
    this.notice.set(null);
    this.failure.set(null);
    this.invalid.set(sets === null);
    if (sets === null) {
      touchAll(this.draft());
      return;
    }
    const logged = session.log !== null;
    this.saving.set(true);
    const request = logged ? this.api.correct(session.id, sets) : this.api.log(session.id, sets);
    request.subscribe({
      next: () => this.afterSave(logged ? 'Your log is corrected.' : 'Your session is logged.'),
      error: (error: unknown) => this.failed(error, logged),
    });
  }

  /** A 409 means the API holds a newer truth: show it. Any other failure keeps the form as typed. */
  private failed(error: unknown, correcting: boolean): void {
    if (error instanceof HttpErrorResponse && error.status === 409) {
      this.afterSave(
        correcting
          ? 'The 72 hour window to correct this log is closed, so it is locked.'
          : 'This session was already logged. Its log is shown below.',
      );
      return;
    }
    this.saving.set(false);
    this.failure.set('Your log was not saved. Check your connection and try again.');
  }

  private afterSave(notice: string): void {
    this.notice.set(notice);
    this.saving.set(false);
    this.loaded.reload();
  }
}
