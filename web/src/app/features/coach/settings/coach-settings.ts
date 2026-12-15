import { Component, inject, signal, WritableSignal } from '@angular/core';
import { FormBuilder, FormGroup, ReactiveFormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { forkJoin, Observable } from 'rxjs';
import { fieldErrors, problemDetail } from '../../../core/api/problem-details';
import { showFieldErrors } from '../../sign-in/server-errors';
import { CoachSettingsApi } from './coach-settings-api';

type Outcome = { kind: 'saving' | 'saved' } | { kind: 'failed'; message: string } | null;

/** The coach's directory entry (bio, sports) and what requests they take (D30), each saved on its own. */
@Component({
  selector: 'app-coach-settings',
  imports: [
    ReactiveFormsModule,
    MatButtonModule,
    MatCheckboxModule,
    MatFormFieldModule,
    MatInputModule,
  ],
  templateUrl: './coach-settings.html',
  styleUrl: './coach-settings.scss',
})
export class CoachSettings {
  private readonly api = inject(CoachSettingsApi);

  protected readonly loading = signal<'loading' | 'failed' | 'ready'>('loading');
  private readonly fb = inject(FormBuilder).nonNullable;
  protected readonly profileForm = this.fb.group({ bio: '', sports: '' });
  protected readonly settingsForm = this.fb.group({
    maxAthletes: this.fb.control<number | null>(null),
    autoAccept: false,
    acceptsSubscriptions: true,
    acceptsExternalReviews: false,
  });
  protected readonly profileOutcome = signal<Outcome>(null);
  protected readonly settingsOutcome = signal<Outcome>(null);

  constructor() {
    forkJoin({ profile: this.api.profile(), settings: this.api.settings() }).subscribe({
      next: ({ profile, settings }) => {
        this.profileForm.setValue({ bio: profile.bio, sports: profile.sports.join(', ') });
        this.settingsForm.setValue(settings);
        this.loading.set('ready');
      },
      error: () => this.loading.set('failed'),
    });
  }

  protected saveProfile(): void {
    const { bio, sports } = this.profileForm.getRawValue();
    const list = sports
      .split(',')
      .map((sport) => sport.trim())
      .filter((sport) => sport !== '');
    this.save(this.profileForm, this.profileOutcome, this.api.saveProfile({ bio, sports: list }), {
      sports: 'sports',
    });
  }

  protected saveSettings(): void {
    this.save(
      this.settingsForm,
      this.settingsOutcome,
      this.api.saveSettings(this.settingsForm.getRawValue()),
    );
  }

  private save(
    form: FormGroup,
    outcome: WritableSignal<Outcome>,
    call: Observable<unknown>,
    renames: Record<string, string> = {},
  ): void {
    outcome.set({ kind: 'saving' });
    call.subscribe({
      next: () => {
        form.markAsPristine();
        outcome.set({ kind: 'saved' });
      },
      error: (error: unknown) => {
        // The API names an invalid sport by its place in the list, such as `sports[1]`.
        const invalid = fieldErrors(error).map((e) => ({
          ...e,
          field: renames[e.field.replace(/\[\d+\]$/, '')] ?? e.field,
        }));
        const placed = showFieldErrors(form, invalid);
        outcome.set({
          kind: 'failed',
          message: placed
            ? 'Some fields are invalid. Correct them and save again.'
            : problemDetail(error, 'The changes were not saved. Try again.'),
        });
      },
    });
  }
}
