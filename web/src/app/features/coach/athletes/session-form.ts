import { HttpErrorResponse } from '@angular/common/http';
import { Component, computed, inject, input, OnInit, output, signal } from '@angular/core';
import {
  AbstractControl,
  FormBuilder,
  NonNullableFormBuilder,
  ReactiveFormsModule,
} from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { fieldErrors, problemDetail } from '../../../core/api/problem-details';
import { Exercise } from '../exercises/exercise-api';
import {
  LOAD_TYPE_LABELS,
  LOAD_TYPES,
  LoadType,
  NOTE_LIMITS,
  PlannedExerciseInput,
} from '../programs/program-api';
import { AthletePlanApi, AthleteSession } from './athlete-plan-api';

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
 * Edits the title, note and exercises of one upcoming session of one athlete's plan, for that
 * athlete only (D31).
 * The same fields and limits as a session of a program draft, which the API checks.
 */
@Component({
  selector: 'app-session-form',
  imports: [
    ReactiveFormsModule,
    MatButtonModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
  ],
  templateUrl: './session-form.html',
  styleUrl: './session-form.scss',
})
export class SessionForm implements OnInit {
  private readonly api = inject(AthletePlanApi);
  private readonly fb = inject(FormBuilder).nonNullable;

  readonly athleteId = input.required<string>();
  readonly session = input.required<AthleteSession>();
  readonly library = input.required<Exercise[]>();
  readonly saved = output<void>();
  readonly cancelled = output<void>();
  /** The athlete logged the session while the coach edited it: the plan must be read again. */
  readonly logged = output<void>();

  protected readonly loadTypes = LOAD_TYPES;
  protected readonly loadTypeLabels = LOAD_TYPE_LABELS;
  protected readonly limits = NOTE_LIMITS;
  protected readonly saving = signal(false);
  protected readonly problems = signal<string[]>([]);
  private readonly names = computed(() => new Map(this.library().map((e) => [e.id, e.name])));

  protected readonly form = this.fb.group({
    title: this.fb.control<string | null>(null),
    note: this.fb.control<string | null>(null),
    exercises: this.fb.array<ReturnType<typeof exerciseGroup>>([]),
  });

  ngOnInit(): void {
    this.form.patchValue({ title: this.session().title, note: this.session().note });
    for (const exercise of this.session().exercises) {
      this.exercises.push(exerciseGroup(this.fb, exercise));
    }
  }

  protected get exercises() {
    return this.form.controls.exercises;
  }

  protected exerciseName(id: string): string {
    return this.names().get(id) ?? 'Unknown exercise';
  }

  protected add(exerciseId: string | null): void {
    if (exerciseId) this.exercises.push(exerciseGroup(this.fb, { exerciseId, ...NEW_EXERCISE }));
  }

  protected remove(index: number): void {
    this.exercises.removeAt(index);
  }

  protected move(index: number, by: -1 | 1): void {
    const control = this.exercises.at(index);
    this.exercises.removeAt(index);
    this.exercises.insert(index + by, control);
  }

  protected save(): void {
    this.saving.set(true);
    this.problems.set([]);
    this.api.editSession(this.athleteId(), this.session().id, this.form.getRawValue()).subscribe({
      next: () => {
        this.saving.set(false);
        this.saved.emit();
      },
      error: (error: unknown) => {
        this.saving.set(false);
        if (error instanceof HttpErrorResponse && error.status === 409) {
          this.problems.set([problemDetail(error, 'The athlete logged this session.')]);
          this.logged.emit();
        } else this.problems.set(this.markInvalid(error));
      },
    });
  }

  /** Marks each field the API rejected, and returns the messages it could not place on a field. */
  private markInvalid(error: unknown): string[] {
    const invalid = fieldErrors(error);
    if (invalid.length === 0)
      return [problemDetail(error, 'The session was not saved. Try again.')];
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
