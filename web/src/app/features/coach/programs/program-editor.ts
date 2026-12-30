import { HttpErrorResponse } from '@angular/common/http';
import { Component, computed, inject, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import {
  AbstractControl,
  FormArray,
  FormBuilder,
  NonNullableFormBuilder,
  ReactiveFormsModule,
} from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { fieldErrors } from '../../../core/api/problem-details';
import { ExerciseApi } from '../exercises/exercise-api';
import {
  Draft,
  LOAD_TYPE_LABELS,
  LOAD_TYPES,
  LoadType,
  NOTE_LIMITS,
  PlannedExerciseInput,
  PlannedSessionInput,
  ProgramApi,
  VersionSummary,
  Week,
} from './program-api';

/** A planned exercise the coach has just added: they still choose its load. */
const NEW_EXERCISE: Omit<PlannedExerciseInput, 'exerciseId'> = {
  sets: 3,
  reps: 5,
  restSeconds: 120,
  loadType: 'KG',
  loadValue: null,
  note: null,
};

/**
 * Edits a program's draft as nested reactive forms (weeks, sessions, planned exercises), saves it
 * against the revision it was read at, and publishes it as the next version. Chosen over CDK drag
 * and drop by trial T3, see docs/DECISIONS.md.
 */
@Component({
  selector: 'app-program-editor',
  imports: [
    ReactiveFormsModule,
    RouterLink,
    MatButtonModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
  ],
  templateUrl: './program-editor.html',
  styleUrl: './program-editor.scss',
})
export class ProgramEditor {
  private readonly api = inject(ProgramApi);
  private readonly fb = inject(FormBuilder).nonNullable;
  protected readonly id = inject(ActivatedRoute).snapshot.paramMap.get('id') ?? '';

  protected readonly loadTypes = LOAD_TYPES;
  protected readonly loadTypeLabels = LOAD_TYPE_LABELS;
  protected readonly limits = NOTE_LIMITS;

  protected readonly loading = signal<'loading' | 'failed' | 'ready'>('loading');
  protected readonly name = signal('');
  protected readonly versions = signal<VersionSummary[]>([]);
  /** What the last save or publication left to tell the coach. */
  protected readonly outcome = signal<
    | { kind: 'saving' | 'saved' | 'conflict' | 'publishing' }
    | { kind: 'published'; number: number }
    | { kind: 'failed'; problems: string[] }
    | null
  >(null);
  protected readonly busy = computed(() =>
    ['saving', 'publishing'].includes(this.outcome()?.kind ?? ''),
  );

  private readonly exerciseApi = inject(ExerciseApi);
  protected readonly library = rxResource({ stream: () => this.exerciseApi.list('') });
  private readonly names = computed(
    () => new Map((this.library.value() ?? []).map((e) => [e.id, e.name])),
  );

  protected readonly form = this.fb.group({
    weeks: this.fb.array<ReturnType<typeof weekGroup>>([]),
  });
  private revision = 0;

  constructor() {
    this.load();
  }

  protected get weeks() {
    return this.form.controls.weeks;
  }

  protected exerciseName(id: string): string {
    return this.names().get(id) ?? 'Unknown exercise';
  }

  /** Reads the draft again, dropping any edit on the page. */
  protected load(): void {
    this.loading.set('loading');
    this.outcome.set(null);
    this.api.get(this.id).subscribe({
      next: (program) => {
        this.name.set(program.name);
        this.versions.set(program.versions);
        this.reset(program.draft);
        this.loading.set('ready');
      },
      error: () => this.loading.set('failed'),
    });
  }

  protected addWeek(): void {
    this.change(this.weeks, (weeks) => weeks.push(weekGroup(this.fb, { sessions: [] })));
  }

  protected addSession(w: number): void {
    this.change(this.sessions(w), (sessions) =>
      sessions.push(sessionGroup(this.fb, { title: null, note: null, exercises: [] })),
    );
  }

  protected addExercise(w: number, s: number, exerciseId: string | null): void {
    if (!exerciseId) return;
    this.change(this.exercises(w, s), (list) =>
      list.push(exerciseGroup(this.fb, { exerciseId, ...NEW_EXERCISE })),
    );
  }

  protected remove(list: FormArray, index: number): void {
    this.change(list, (l) => l.removeAt(index));
  }

  protected move(list: FormArray, index: number, by: -1 | 1): void {
    this.change(list, (l) => {
      const control = l.at(index);
      l.removeAt(index);
      l.insert(index + by, control);
    });
  }

  protected sessions(w: number) {
    return this.weeks.at(w).controls.sessions;
  }

  protected exercises(w: number, s: number) {
    return this.sessions(w).at(s).controls.exercises;
  }

  protected save(): void {
    this.outcome.set({ kind: 'saving' });
    this.api.saveDraft(this.id, { revision: this.revision, ...this.form.getRawValue() }).subscribe({
      next: (draft) => {
        this.revision = draft.revision;
        this.form.markAsPristine();
        this.outcome.set({ kind: 'saved' });
      },
      error: (error: unknown) => {
        // A stale revision keeps the coach's edits on the page: only "Reload the draft" drops them.
        if (error instanceof HttpErrorResponse && error.status === 409)
          this.outcome.set({ kind: 'conflict' });
        else this.outcome.set({ kind: 'failed', problems: this.markInvalid(error) });
      },
    });
  }

  protected publish(): void {
    this.outcome.set({ kind: 'publishing' });
    this.api.publish(this.id).subscribe({
      next: (version) => {
        this.versions.update((versions) => [
          ...versions,
          { number: version.number, publishedAt: version.publishedAt },
        ]);
        this.outcome.set({ kind: 'published', number: version.number });
      },
      error: (error: unknown) =>
        this.outcome.set({
          kind: 'failed',
          problems: [detail(error, 'The program was not published.')],
        }),
    });
  }

  private reset(draft: Draft): void {
    this.revision = draft.revision;
    this.weeks.clear();
    for (const week of draft.weeks) this.weeks.push(weekGroup(this.fb, week));
    this.form.markAsPristine();
  }

  /** A change to the structure counts as an edit, like typing in a field does. */
  private change<T extends FormArray>(list: T, edit: (list: T) => void): void {
    edit(list);
    list.markAsDirty();
    if (this.outcome()?.kind !== 'conflict') this.outcome.set(null);
  }

  /**
   * Marks each field the API rejected, and returns the messages it could not place on a field.
   * The API names fields by their path in the draft, for example `weeks[0].sessions[1].exercises[2].sets`.
   */
  private markInvalid(error: unknown): string[] {
    const invalid = fieldErrors(error);
    if (invalid.length === 0) return [detail(error, 'The draft was not saved. Try again.')];
    const unplaced: string[] = [];
    for (const { field, message } of invalid) {
      // `loadValueInRange` is the API's check that an RPE is at most 10: it belongs to `loadValue`.
      const control: AbstractControl | null = this.form.get(
        field.replace(/InRange$/, '').replace(/\[(\d+)\]/g, '.$1'),
      );
      if (control) {
        control.setErrors({ server: message });
        control.markAsTouched();
      } else unplaced.push(message);
    }
    return unplaced.length > 0
      ? unplaced
      : ['Some fields are invalid. Correct them and save again.'];
  }
}

function weekGroup(fb: NonNullableFormBuilder, week: Week) {
  return fb.group({
    sessions: fb.array(week.sessions.map((session) => sessionGroup(fb, session))),
  });
}

function sessionGroup(fb: NonNullableFormBuilder, session: PlannedSessionInput) {
  return fb.group({
    title: fb.control<string | null>(session.title),
    note: fb.control<string | null>(session.note),
    exercises: fb.array(session.exercises.map((exercise) => exerciseGroup(fb, exercise))),
  });
}

function exerciseGroup(fb: NonNullableFormBuilder, exercise: PlannedExerciseInput) {
  return fb.group({
    exerciseId: fb.control(exercise.exerciseId ?? ''),
    sets: fb.control<number | null>(exercise.sets),
    reps: fb.control<number | null>(exercise.reps),
    restSeconds: fb.control<number | null>(exercise.restSeconds),
    loadType: fb.control<LoadType>(exercise.loadType ?? 'KG'),
    loadValue: fb.control<number | null>(exercise.loadValue),
    note: fb.control<string | null>(exercise.note),
  });
}

/** The `detail` of a Problem Details response, or the fallback. */
function detail(error: unknown, fallback: string): string {
  const text: unknown =
    error instanceof HttpErrorResponse
      ? (error.error as { detail?: unknown } | null)?.detail
      : null;
  return typeof text === 'string' ? text : fallback;
}
