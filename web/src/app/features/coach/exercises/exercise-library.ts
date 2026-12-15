import { Component, DestroyRef, inject, signal } from '@angular/core';
import { rxResource, takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { debounceTime, Subject } from 'rxjs';
import { EXERCISE_TYPE_LABELS, Exercise, ExerciseApi } from './exercise-api';
import { ExerciseForm } from './exercise-form';

const SEARCH_DELAY_MS = 250;

/** The coach's view of the exercise library: the shared exercises, read-only, and their own. */
@Component({
  selector: 'app-exercise-library',
  imports: [MatButtonModule, MatFormFieldModule, MatInputModule, ExerciseForm],
  templateUrl: './exercise-library.html',
  styleUrl: './exercise-library.scss',
})
export class ExerciseLibrary {
  private readonly api = inject(ExerciseApi);

  protected readonly typeLabels = EXERCISE_TYPE_LABELS;
  protected readonly query = signal('');
  /** The exercise being edited, `'new'` while one is being created, or nothing. */
  protected readonly editing = signal<Exercise | 'new' | null>(null);
  protected readonly confirmingDelete = signal<Exercise | null>(null);
  protected readonly deleteFailed = signal(false);

  protected readonly exercises = rxResource({
    params: () => this.query(),
    stream: ({ params }) => this.api.list(params),
  });

  private readonly typed = new Subject<string>();

  constructor() {
    this.typed
      .pipe(debounceTime(SEARCH_DELAY_MS), takeUntilDestroyed(inject(DestroyRef)))
      .subscribe((text) => this.query.set(text.trim()));
  }

  protected search(text: string): void {
    this.typed.next(text);
  }

  protected saved(): void {
    this.editing.set(null);
    this.exercises.reload();
  }

  protected askToDelete(exercise: Exercise): void {
    this.deleteFailed.set(false);
    this.confirmingDelete.set(exercise);
  }

  protected delete(exercise: Exercise): void {
    this.api.delete(exercise.id).subscribe({
      next: () => this.afterDelete(false),
      error: () => this.afterDelete(true),
    });
  }

  private afterDelete(failed: boolean): void {
    this.confirmingDelete.set(null);
    this.deleteFailed.set(failed);
    this.exercises.reload();
  }
}
