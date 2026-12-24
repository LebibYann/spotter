import { HttpErrorResponse } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { Router, RouterLink } from '@angular/router';
import { fieldErrors } from '../../core/api/problem-details';
import { Session } from '../../core/auth/session';
import { AuthApi, SignUpRole } from './auth-api';
import { homeFor } from './role-home';
import { showFieldErrors } from './server-errors';

/**
 * Creates a coach or an athlete account (D28) and signs the new user in. Nobody is preselected: the role
 * cannot be changed afterwards. Submitting without one says what is missing, because the role is the one
 * thing the API cannot judge: it picks the route. The API judges every other field.
 */
@Component({
  selector: 'app-sign-up',
  imports: [
    ReactiveFormsModule,
    RouterLink,
    MatButtonModule,
    MatFormFieldModule,
    MatInputModule,
  ],
  templateUrl: './sign-up.html',
  styleUrl: './auth-page.scss',
})
export class SignUp {
  protected readonly saving = signal(false);
  protected readonly failure = signal<string | null>(null);
  protected readonly roleMissing = signal(false);

  private readonly api = inject(AuthApi);
  private readonly session = inject(Session);
  private readonly router = inject(Router);
  protected readonly form = inject(FormBuilder).nonNullable.group({
    role: null as SignUpRole | null,
    name: '',
    email: '',
    password: '',
  });

  constructor() {
    this.form.controls.role.valueChanges
      .pipe(takeUntilDestroyed())
      .subscribe(() => this.roleMissing.set(false));
  }

  protected submit(): void {
    const { role, ...draft } = this.form.getRawValue();
    this.roleMissing.set(role === null);
    if (role === null) return;
    this.saving.set(true);
    this.failure.set(null);
    this.api.signUp(role, draft).subscribe({
      next: ({ token }) => {
        this.session.start(token);
        void this.router.navigateByUrl(homeFor(this.session.user()));
      },
      error: (error: unknown) => {
        this.saving.set(false);
        const shown = showFieldErrors(this.form, fieldErrors(error));
        if (!shown && !this.emailTaken(error)) this.failure.set('The account was not created. Try again.');
      },
    });
  }

  private emailTaken(error: unknown): boolean {
    if (!(error instanceof HttpErrorResponse) || error.status !== 409) return false;
    this.form.controls.email.setErrors({ server: 'An account already uses this email.' });
    return true;
  }
}
