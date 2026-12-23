import { HttpErrorResponse } from '@angular/common/http';
import { Component, computed, inject, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { ReactiveFormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { map } from 'rxjs';
import { AthleteSession, SessionApi } from '../athlete-api';
import {
  dayLabel,
  describeTarget,
  exerciseName,
  instantLabel,
  isoDate,
  statusOf,
} from '../session-view';
import { VersionBadge } from '../version-badge';
import { fieldErrors, problemDetail } from '../../../core/api/problem-details';
import { Session } from '../../../core/auth/session';
import { DraftKey, DraftStore } from './draft-store';
import {
  ExerciseDraft,
  LIMITS,
  describeRefusal,
  toLoggedSets,
  draftOf,
  restore,
  touchAll,
} from './log-form';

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
  private readonly drafts = inject(DraftStore);
  private readonly athlete = inject(Session).user;

  protected readonly limits = LIMITS;
  protected readonly describeTarget = describeTarget;
  protected readonly dayLabel = dayLabel;
  protected readonly instantLabel = instantLabel;
  protected readonly exerciseName = exerciseName;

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

  protected readonly session = computed<AthleteSession | null>(() => this.loaded.value() ?? null);
  protected readonly status = computed(() => {
    const session = this.session();
    return session ? statusOf(session) : null;
  });
  /** What names this athlete's unsaved sets for this session, at the version being shown. */
  private readonly draftKey = computed<DraftKey | null>(() => {
    const athlete = this.athlete();
    const session = this.session();
    return athlete && session
      ? { athleteId: athlete.id, sessionId: session.id, version: session.version }
      : null;
  });
  /**
   * The sets being edited: built from the session each time it loads, then given back what the athlete
   * typed on this device for this version. Typing keeps them (see `keep`), so a rebuild loses nothing.
   */
  protected readonly draft = computed<ExerciseDraft[]>(() => {
    const session = this.session();
    if (!session || this.status() === 'LOCKED') return [];
    const draft = draftOf(session);
    const key = this.draftKey();
    const stored = key ? this.drafts.read(key) : null;
    if (stored) restore(draft, stored);
    return draft;
  });
  /** The version of sets typed earlier that this session no longer is, which are not restored. */
  protected readonly otherVersion = computed(() => {
    const key = this.draftKey();
    return key && this.status() !== 'LOCKED' ? this.drafts.otherVersion(key) : null;
  });

  /** Keeps what is typed on this device, on every change, until it is saved. */
  protected keep(): boolean {
    const key = this.draftKey();
    return key !== null && this.status() !== 'LOCKED' && this.drafts.write(key, this.draft());
  }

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

  /**
   * A 409 means the API holds a newer truth: show it. Any other failure keeps the form as typed and
   * says what happened. A 401 reaches the page only when the athlete did not sign in again.
   */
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
    const kept = this.keep() ? ' Your sets are kept on this device.' : '';
    this.failure.set(`Your log was not saved.${kept} ${this.why(error)}`);
  }

  private why(error: unknown): string {
    switch (error instanceof HttpErrorResponse ? error.status : null) {
      case 0:
        return 'Check your connection and try again.';
      case 400: {
        const refused = fieldErrors(error).map((refusal) => describeRefusal(this.draft(), refusal));
        return refused.length > 0
          ? `Fix these and save again: ${refused.join(' ')}`
          : problemDetail(error, 'The sets were refused.');
      }
      case 401:
        return 'You are signed out. Save again to sign in and send your sets.';
      default:
        return 'Something went wrong on our side. Try again in a moment.';
    }
  }

  private afterSave(notice: string): void {
    const key = this.draftKey();
    if (key) this.drafts.clearSession(key);
    this.notice.set(notice);
    this.saving.set(false);
    this.loaded.reload();
  }
}
