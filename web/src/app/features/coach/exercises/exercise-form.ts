import { Component, inject, input, OnInit, output, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { fieldErrors } from '../../../core/api/problem-details';
import { EXERCISE_TYPE_LABELS, EXERCISE_TYPES, Exercise, ExerciseApi, ExerciseDraft } from './exercise-api';

/** Creates an exercise, or renames and retypes the one it is given. The API judges every field. */
@Component({
  selector: 'app-exercise-form',
  imports: [ReactiveFormsModule, MatButtonModule, MatFormFieldModule, MatInputModule, MatSelectModule],
  templateUrl: './exercise-form.html',
  styleUrl: './exercise-form.scss',
})
export class ExerciseForm implements OnInit {
  readonly exercise = input<Exercise>();
  readonly saved = output<void>();
  readonly cancelled = output<void>();

  protected readonly types = EXERCISE_TYPES;
  protected readonly typeLabels = EXERCISE_TYPE_LABELS;
  protected readonly saving = signal(false);
  protected readonly failure = signal<string | null>(null);

  private readonly api = inject(ExerciseApi);
  protected readonly form = inject(FormBuilder).nonNullable.group({
    name: '',
    type: null as Exercise['type'] | null,
  });

  ngOnInit(): void {
    const exercise = this.exercise();
    if (exercise) this.form.setValue({ name: exercise.name, type: exercise.type });
  }

  protected submit(): void {
    const draft: ExerciseDraft = this.form.getRawValue();
    const exercise = this.exercise();
    const request = exercise ? this.api.update(exercise.id, draft) : this.api.create(draft);
    this.saving.set(true);
    this.failure.set(null);
    request.subscribe({
      next: () => this.saved.emit(),
      error: (error: unknown) => {
        this.saving.set(false);
        const invalid = fieldErrors(error);
        for (const { field, message } of invalid) {
          if (field === 'name' || field === 'type') this.form.controls[field].setErrors({ server: message });
        }
        if (invalid.length === 0) this.failure.set('The exercise was not saved. Try again.');
      },
    });
  }
}
