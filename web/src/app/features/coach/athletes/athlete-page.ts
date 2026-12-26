import { HttpErrorResponse } from '@angular/common/http';
import { NgTemplateOutlet } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { MatMenuModule } from '@angular/material/menu';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { problemDetail } from '../../../core/api/problem-details';
import { Today } from '../../../core/api/today';
import { AppDatePipe } from '../../../shared/app-date.pipe';
import { StatusChip } from '../../../shared/status-chip';
import { ExerciseApi } from '../exercises/exercise-api';
import { LOAD_TYPE_LABELS, PlannedExercise, ProgramApi } from '../programs/program-api';
import { AthleteAdherenceStrip, CycleName } from './athlete-adherence';
import { AthleteLog } from './athlete-log';
import { AthleteLogApi } from './athlete-log-api';
import { AthleteMaxes } from './athlete-maxes';
import { AthletePlanApi, AthleteSession } from './athlete-plan-api';
import { EndSubscriptionDialog } from './end-subscription-dialog';
import { groupBy } from './group-by';
import { LoggedSession, loadText } from './logged-session';
import { exerciseName as sessionExerciseName } from '../../athlete/session-view';
import { SessionForm } from './session-form';
import { SubscriptionApi } from './subscription-api';

/** How many upcoming sessions "Coming up" lists. */
const COMING_UP = 3;
/** A request takes 92 days at most, both ends included. */
const WINDOW_DAYS = 92;
/** An athlete can log a session before its day, so the window reaches a week past today. */
const DAYS_AHEAD = 7;

/** Where an edit form opens: under "Coming up" or inside the full plan. */
type EditPlace = 'coming' | 'plan';

interface WeekGroup {
  key: string;
  heading: string;
  from: string;
  to: string;
  sessions: AthleteSession[];
}

/** A calendar day moved by `days`, as `yyyy-MM-dd`, whatever zone the browser is in. */
function shift(day: string, days: number): string {
  const [year, month, date] = day.split('-').map(Number);
  return new Date(Date.UTC(year, month - 1, date + days)).toISOString().slice(0, 10);
}

/**
 * One athlete the coach follows, built around "is this athlete on track?": who they are and where they
 * are in their program, how they are doing, what they lifted last, what is coming, and the full plan,
 * with their maxes at the side. The coach can edit an upcoming session and end the subscription.
 */
@Component({
  selector: 'app-athlete-page',
  imports: [
    AppDatePipe,
    RouterLink,
    MatButtonModule,
    MatMenuModule,
    NgTemplateOutlet,
    SessionForm,
    AthleteAdherenceStrip,
    AthleteLog,
    AthleteMaxes,
    LoggedSession,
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
  private readonly logApi = inject(AthleteLogApi);
  private readonly todayApi = inject(Today);
  protected readonly id = inject(ActivatedRoute).snapshot.paramMap.get('id') ?? '';

  protected readonly plan = rxResource({ stream: () => this.plans.plan(this.id) });
  /** The day the API calls today (D44): "today" and "to come" are read against it. */
  protected readonly today = rxResource({ stream: () => this.todayApi.date() });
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

  /**
   * 92 days ending a week past today, or at the last session in "Coming up" if that is later. They hold the
   * last logged session and the kilograms of the sessions to come, which only the API works out (R3).
   * Older logs wait behind "All logged sessions".
   */
  private readonly windowEnd = computed(() => {
    if (!this.plan.hasValue() || !this.today.hasValue()) return undefined;
    const ahead = shift(this.today.value(), DAYS_AHEAD);
    const last = this.coming().at(-1)?.on;
    return last !== undefined && last > ahead ? last : ahead;
  });
  protected readonly recent = rxResource({
    params: () => this.windowEnd(),
    stream: ({ params: to }) => this.logApi.sessions(this.id, shift(to, 1 - WINDOW_DAYS), to),
  });
  private readonly detailed = computed(
    () => new Map((this.recent.hasValue() ? this.recent.value() : []).map((s) => [s.id, s])),
  );
  protected readonly lastSession = computed(() => {
    if (!this.recent.hasValue()) return undefined;
    return [...this.recent.value()].reverse().find((session) => session.log !== null);
  });

  /** The plan in date order. */
  protected readonly sessions = computed(() =>
    [...(this.plan.value()?.sessions ?? [])].sort((a, b) => a.on.localeCompare(b.on)),
  );
  /** Adherence names a cycle by its assignment only; the plan's sessions, by date, say what it is. */
  protected readonly cycleNames = computed(() => {
    const names = new Map<string, CycleName>();
    for (const session of this.sessions()) {
      if (!names.has(session.assignmentId)) {
        names.set(session.assignmentId, { program: this.programName(session), from: session.on });
      }
    }
    return names;
  });
  protected readonly editedByHand = computed(
    () =>
      new Set(
        this.sessions()
          .filter((s) => s.editedByHand)
          .map((s) => s.id),
      ),
  );
  protected readonly outdated = computed(() => new Set(this.plan.value()?.outdatedEdits ?? []));

  /** The newest version each cycle's sessions follow: a session on an older one names its version. */
  private readonly latestVersions = computed(() => {
    const latest = new Map<string, number>();
    for (const session of this.sessions()) {
      latest.set(
        session.assignmentId,
        Math.max(latest.get(session.assignmentId) ?? 0, session.version),
      );
    }
    return latest;
  });

  /** Where the athlete is: the next session due, or the last one when the plan is over. */
  protected readonly overview = computed(() => {
    const sessions = this.sessions();
    if (!this.today.hasValue() || sessions.length === 0) return null;
    const today = this.today.value();
    const current =
      sessions.find((session) => session.on >= today) ?? sessions[sessions.length - 1];
    const cycle = sessions.filter((session) => session.assignmentId === current.assignmentId);
    return {
      program: this.programName(current),
      version: this.latestVersions().get(current.assignmentId) ?? current.version,
      week: current.week,
      weeks: Math.max(...cycle.map((session) => session.week)),
    };
  });

  /** The upcoming sessions the athlete has not logged: today and later. */
  protected readonly coming = computed(() => {
    if (!this.today.hasValue()) return [];
    const today = this.today.value();
    return this.sessions()
      .filter((session) => !session.logged && session.on >= today)
      .slice(0, COMING_UP);
  });

  protected readonly weeks = computed<WeekGroup[]>(() => {
    const sessions = this.sessions();
    const several = new Set(sessions.map((session) => session.assignmentId)).size > 1;
    const groups = groupBy(sessions, (session) => `${session.assignmentId}/${session.week}`);
    return Array.from(groups, ([key, inWeek]) => ({
      key,
      heading: several
        ? `${this.programName(inWeek[0])}, week ${inWeek[0].week}`
        : `Week ${inWeek[0].week}`,
      from: inWeek[0].on,
      to: inWeek[inWeek.length - 1].on,
      sessions: inWeek,
    }));
  });

  /** The session being edited, and the place its form opens in. */
  protected readonly editing = signal<{ id: string; place: EditPlace } | null>(null);
  protected readonly failure = signal<string | null>(null);
  protected readonly ending = signal(false);
  protected readonly showLog = signal(false);

  /** A 404 is what the API answers for an athlete the coach does not coach, ended or never (R1). */
  protected readonly notCoached = computed(() => {
    const error = this.plan.error();
    const cause: unknown = error instanceof Error ? (error.cause ?? error) : error;
    return cause instanceof HttpErrorResponse && cause.status === 404;
  });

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

  /**
   * A session to come in a line per exercise: "Back Squat 3×8 · 112.5 kg". The load is the target the API
   * computed from the current max (R3): kilograms, an RPE, or no max yet. Until the API has answered, or if
   * it does not, the line has no load, and never a % of max the coach would have to work out.
   */
  protected summary(session: AthleteSession): { text: string; noMax: boolean }[] {
    const found = this.detailed().get(session.id);
    if (found) {
      return found.exercises.map((exercise) => ({
        text: `${sessionExerciseName(exercise)} ${exercise.sets}×${exercise.reps} · ${loadText(exercise)}`,
        noMax: exercise.target.kind === 'NO_MAX',
      }));
    }
    return session.exercises.map((exercise) => ({
      text: `${this.exerciseName(exercise)} ${exercise.sets}×${exercise.reps}`,
      noMax: false,
    }));
  }

  /** A version is named only where it differs from the newest one the athlete's plan follows. */
  protected versionNote(session: AthleteSession): string | null {
    const latest = this.latestVersions().get(session.assignmentId);
    return latest !== undefined && session.version !== latest ? `Version ${session.version}` : null;
  }

  /** "Session 3", and "Session 3, version 1" where the session follows an older version. */
  protected where(session: AthleteSession): string {
    const note = this.versionNote(session);
    return note
      ? `Session ${session.session}, ${note.toLowerCase()}`
      : `Session ${session.session}`;
  }

  protected isEditing(place: EditPlace, session: AthleteSession): boolean {
    const editing = this.editing();
    return editing?.id === session.id && editing.place === place;
  }

  protected edit(session: AthleteSession, place: EditPlace): void {
    this.editing.set({ id: session.id, place });
  }

  /** The main action: edit the first session still to come, where "Coming up" shows it. */
  protected editNext(): void {
    const next = this.coming()[0];
    if (!next) return;
    this.edit(next, 'coming');
    document.getElementById('coming-up')?.scrollIntoView?.({ block: 'start' });
  }

  protected edited(): void {
    this.editing.set(null);
    this.reload();
  }

  /** The athlete logged the session meanwhile: read the plan again so the page says so. */
  protected loggedMeanwhile(): void {
    this.reload();
  }

  /** The plan, and the kilograms that follow from it. */
  private reload(): void {
    this.plan.reload();
    this.recent.reload();
  }

  protected dropEdit(session: AthleteSession): void {
    this.failure.set(null);
    this.plans.dropEdit(this.id, session.id).subscribe({
      next: () => this.reload(),
      error: (error: unknown) => {
        this.failure.set(problemDetail(error, 'The edit was not dropped. Try again.'));
        this.reload();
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
