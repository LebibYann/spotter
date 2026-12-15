import { Component, computed, inject, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { fieldErrors } from '../../../core/api/problem-details';
import { showFieldErrors } from '../../sign-in/server-errors';
import { MaxApi, MaxEntry } from '../athlete-api';
import { exerciseLabel, ExerciseNames } from '../exercise-names';
import { dayLabel, isoDate } from '../session-view';

const SOURCE_LABELS: Record<MaxEntry['source'], string> = {
  TESTED: 'Tested',
  ESTIMATED: 'Estimated from a set',
};

interface ExerciseOption {
  id: string;
  name: string;
}

/**
 * The athlete's maxes: the current one per exercise, a form to record a tested max, and the history
 * of one exercise at a time. The API estimates a max from logged sets (R4); this page only shows them.
 */
@Component({
  selector: 'app-maxes-page',
  imports: [MatButtonModule, ReactiveFormsModule, RouterLink],
  templateUrl: './maxes-page.html',
  styleUrl: './maxes-page.scss',
})
export class MaxesPage {
  private readonly api = inject(MaxApi);
  private readonly exerciseNames = inject(ExerciseNames);

  protected readonly sourceLabels = SOURCE_LABELS;
  protected readonly dayLabel = dayLabel;
  protected readonly label = exerciseLabel;

  /** An exercise the athlete came here for, for example from a load that cannot be computed. */
  private readonly requested = inject(ActivatedRoute).snapshot.queryParamMap.get('exercise');

  protected readonly saving = signal(false);
  protected readonly notice = signal<string | null>(null);
  protected readonly failure = signal<string | null>(null);
  protected readonly showing = signal<string | null>(null);

  protected readonly current = rxResource({ stream: () => this.api.current() });
  protected readonly names = rxResource({ stream: () => this.exerciseNames.load() });
  protected readonly history = rxResource({
    params: () => this.showing() ?? undefined,
    stream: ({ params }) => this.api.history(params),
  });

  /** The shared library, plus any exercise the athlete already has a max on or came here for. */
  protected readonly options = computed<ExerciseOption[]>(() => {
    const names = this.names.value() ?? new Map<string, string>();
    const options = new Map(names);
    const others = [this.requested, ...(this.current.value() ?? []).map((max) => max.exerciseId)];
    for (const id of others) {
      if (id && !options.has(id))
        options.set(id, `Exercise from your plan ${options.size - names.size + 1}`);
    }
    return Array.from(options, ([id, name]) => ({ id, name }));
  });

  protected readonly form = new FormGroup({
    exerciseId: new FormControl(this.requested ?? '', {
      nonNullable: true,
      validators: [Validators.required],
    }),
    kg: new FormControl<number | null>(null, [
      Validators.required,
      Validators.min(0.01),
      Validators.max(9999.99),
    ]),
    testedOn: new FormControl(isoDate(new Date()), {
      nonNullable: true,
      validators: [Validators.required],
    }),
  });

  protected save(): void {
    if (this.saving()) return;
    this.notice.set(null);
    this.failure.set(null);
    const { exerciseId, kg, testedOn } = this.form.getRawValue();
    if (this.form.invalid || kg === null) {
      this.form.markAllAsTouched();
      return;
    }
    this.saving.set(true);
    this.api.recordTest({ exerciseId, kg, testedOn }).subscribe({
      next: () => {
        this.saving.set(false);
        this.notice.set('Your max is recorded.');
        this.form.controls.kg.reset(null);
        this.current.reload();
        if (this.showing()) this.history.reload();
      },
      error: (error: unknown) => {
        this.saving.set(false);
        if (!showFieldErrors(this.form, fieldErrors(error))) {
          this.failure.set('Your max was not saved. Check your connection and try again.');
        }
      },
    });
  }

  protected toggleHistory(exerciseId: string): void {
    this.showing.set(this.showing() === exerciseId ? null : exerciseId);
  }
}
