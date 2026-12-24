import { Component, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { Router, RouterLink } from '@angular/router';
import { fieldErrors } from '../../core/api/problem-details';
import { Session } from '../../core/auth/session';
import { AuthApi } from './auth-api';
import { DemoEntry } from './demo-entry';
import { homeFor } from './role-home';
import { showFieldErrors, signInFailure } from './server-errors';

/**
 * Signs a user in, whatever their role, and sends them to their role's home. The API judges every field.
 * Where the demo runs, it comes first: it is how most visitors come in.
 */
@Component({
  selector: 'app-sign-in',
  imports: [
    ReactiveFormsModule,
    RouterLink,
    MatButtonModule,
    MatFormFieldModule,
    MatInputModule,
    DemoEntry,
  ],
  templateUrl: './sign-in.html',
  styleUrl: './auth-page.scss',
})
export class SignIn {
  protected readonly saving = signal(false);
  protected readonly failure = signal<string | null>(null);

  private readonly api = inject(AuthApi);
  private readonly session = inject(Session);
  private readonly router = inject(Router);
  protected readonly form = inject(FormBuilder).nonNullable.group({ email: '', password: '' });
  /** Shown only where the demo runs (D39). */
  protected readonly demo = toSignal(this.api.demoAvailable(), { initialValue: false });

  protected submit(): void {
    this.saving.set(true);
    this.failure.set(null);
    this.api.signIn(this.form.getRawValue()).subscribe({
      next: ({ token }) => {
        this.session.start(token);
        void this.router.navigateByUrl(homeFor(this.session.user()));
      },
      error: (error: unknown) => {
        this.saving.set(false);
        if (!showFieldErrors(this.form, fieldErrors(error))) this.failure.set(signInFailure(error));
      },
    });
  }
}
