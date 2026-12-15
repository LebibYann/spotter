import { Component, inject, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { Router, RouterLink } from '@angular/router';
import { fieldErrors } from '../../../core/api/problem-details';
import { ProgramApi } from './program-api';

/** The coach's programs, and a way to start a new one. */
@Component({
  selector: 'app-program-list',
  imports: [ReactiveFormsModule, RouterLink, MatButtonModule, MatFormFieldModule, MatInputModule],
  templateUrl: './program-list.html',
  styleUrl: './program-list.scss',
})
export class ProgramList {
  private readonly api = inject(ProgramApi);
  private readonly router = inject(Router);

  protected readonly programs = rxResource({ stream: () => this.api.list() });
  protected readonly creating = signal(false);
  protected readonly saving = signal(false);
  protected readonly failure = signal<string | null>(null);
  protected readonly form = inject(FormBuilder).nonNullable.group({ name: '' });

  protected startCreating(): void {
    this.form.reset();
    this.failure.set(null);
    this.creating.set(true);
  }

  protected create(): void {
    this.saving.set(true);
    this.failure.set(null);
    this.api.create(this.form.getRawValue().name).subscribe({
      next: ({ id }) => void this.router.navigate(['/coach/programs', id]),
      error: (error: unknown) => {
        this.saving.set(false);
        const invalid = fieldErrors(error).find((e) => e.field === 'name');
        if (invalid) this.form.controls.name.setErrors({ server: invalid.message });
        else this.failure.set('The program was not created. Try again.');
      },
    });
  }
}
