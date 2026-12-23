import { HttpErrorResponse } from '@angular/common/http';
import { Component, computed, inject, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { problemDetail } from '../../../core/api/problem-details';
import { ExerciseApi } from '../exercises/exercise-api';
import { LOAD_TYPE_LABELS, PlannedExercise, ProgramApi } from '../programs/program-api';
import { AthleteAdherence, CycleName } from './athlete-adherence';
import { AthleteLog } from './athlete-log';
import { AthletePlanApi, AthleteSession } from './athlete-plan-api';
import { EndSubscriptionDialog } from './end-subscription-dialog';
import { SessionForm } from './session-form';
import { SubscriptionApi } from './subscription-api';
import { AppDatePipe } from '../../../shared/app-date.pipe';
import { StatusChip } from '../../../shared/status-chip';

/**
 * One athlete the coach follows: their plan, with the sessions edited by hand flagged and the ones
 * the athlete logged marked, an edit for one upcoming session, their weekly adherence, what they logged
 * with their maxes, and a way to end the subscription.
 */
@Component({
  selector: 'app-athlete-page',
  imports: [
    AppDatePipe,
    RouterLink,
    MatButtonModule,
    SessionForm,
    AthleteAdherence,
    AthleteLog,
    StatusChip,
  ],
  templateUrl: './athlete-page.html',
  styleUrl: './athlete-page.scss',
})
export class AthletePage {
  private readonly plans = inject(AthletePlanApi);
  private readonly subscriptions = inject(SubscriptionApi);
  private readonly dialog = inject(MatDialog);
  private readonly router = inject(Router);
  private readonly programApi = inject(ProgramApi);
  private readonly exerciseApi = inject(ExerciseApi);
  protected readonly id = inject(ActivatedRoute).snapshot.paramMap.get('id') ?? '';

  protected readonly plan = rxResource({ stream: () => this.plans.plan(this.id) });
  /** The active subscription to this athlete: it names them and is what ending acts on. */
  protected readonly subscription = rxResource({
    stream: () => this.subscriptions.list('ACTIVE'),
  });
  protected readonly athlete = computed(() =>
    this.subscription.value()?.find((subscription) => subscription.athleteId === this.id),
  );
  private readonly programs = rxResource({ stream: () => this.programApi.list() });
  protected readonly library = rxResource({ stream: () => this.exerciseApi.list('') });
  private readonly programNames = computed(
    () => new Map((this.programs.value() ?? []).map((program) => [program.id, program.name])),
  );
  protected readonly exerciseNames = computed(
    () => new Map((this.library.value() ?? []).map((exercise) => [exercise.id, exercise.name])),
  );

  /** Adherence names a cycle by its assignment only; the plan's sessions, by date, say what it is. */
  protected readonly cycleNames = computed(() => {
    const names = new Map<string, CycleName>();
    for (const session of this.plan.value()?.sessions ?? []) {
      if (!names.has(session.assignmentId)) {
        names.set(session.assignmentId, { program: this.programName(session), from: session.on });
      }
    }
    return names;
  });

  /** The session being edited. */
  protected readonly editing = signal<string | null>(null);
  protected readonly failure = signal<string | null>(null);
  protected readonly ending = signal(false);

  /** A 404 is what the API answers for an athlete the coach does not coach, ended or never (R1). */
  protected readonly notCoached = computed(() => {
    const error = this.plan.error();
    const cause: unknown = error instanceof Error ? (error.cause ?? error) : error;
    return cause instanceof HttpErrorResponse && cause.status === 404;
  });
  protected readonly outdated = computed(() => new Set(this.plan.value()?.outdatedEdits ?? []));

  protected programName(session: AthleteSession): string {
    return this.programNames().get(session.programId) ?? 'Program';
  }

  protected exerciseName(exercise: PlannedExercise): string {
    return this.exerciseNames().get(exercise.exerciseId) ?? 'Unknown exercise';
  }

  /** The load as the coach planned it; a % of max stays a % of max, the athlete's page computes the kilograms. */
  protected load(exercise: PlannedExercise): string {
    return exercise.loadType === 'RPE'
      ? `RPE ${exercise.loadValue}`
      : `${exercise.loadValue} ${LOAD_TYPE_LABELS[exercise.loadType]}`;
  }

  protected edited(): void {
    this.editing.set(null);
    this.plan.reload();
  }

  /** The athlete logged the session meanwhile: read the plan again so the page says so. */
  protected loggedMeanwhile(): void {
    this.plan.reload();
  }

  protected dropEdit(session: AthleteSession): void {
    this.failure.set(null);
    this.plans.dropEdit(this.id, session.id).subscribe({
      next: () => this.plan.reload(),
      error: (error: unknown) => {
        this.failure.set(problemDetail(error, 'The edit was not dropped. Try again.'));
        this.plan.reload();
      },
    });
  }

  protected confirmEnd(): void {
    const subscription = this.athlete();
    if (!subscription) return;
    this.dialog
      .open(EndSubscriptionDialog, { data: { athleteName: subscription.athleteName } })
      .afterClosed()
      .subscribe((confirmed: boolean | undefined) => {
        if (confirmed) this.end(subscription.id);
      });
  }

  private end(subscriptionId: string): void {
    this.ending.set(true);
    this.failure.set(null);
    this.subscriptions.end(subscriptionId).subscribe({
      next: () => void this.router.navigate(['/coach/athletes']),
      error: (error: unknown) => {
        this.ending.set(false);
        this.failure.set(problemDetail(error, 'The subscription was not ended. Try again.'));
      },
    });
  }
}
