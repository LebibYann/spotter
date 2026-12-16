import { Component, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { Router, RouterLink } from '@angular/router';
import { Observable } from 'rxjs';
import { HttpErrorResponse } from '@angular/common/http';
import { fieldErrors } from '../../core/api/problem-details';
import { Session } from '../../core/auth/session';
import { AuthApi, SignUpRole, TokenResponse } from './auth-api';
import { homeFor } from './role-home';
import { showFieldErrors } from './server-errors';

/** Wrong email and wrong password get the same words, so the page does not say which was wrong. */
const WRONG_CREDENTIALS = 'The email or the password is wrong.';

/** Signs a user in, whatever their role, and sends them to their role's home. The API judges every field. */
@Component({
  selector: 'app-sign-in',
  imports: [ReactiveFormsModule, RouterLink, MatButtonModule, MatFormFieldModule, MatInputModule],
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
    this.start(this.api.signIn(this.form.getRawValue()));
  }

  protected tryAs(role: SignUpRole): void {
    this.start(this.api.demoSignIn(role));
  }

  private start(signIn: Observable<TokenResponse>): void {
    this.saving.set(true);
    this.failure.set(null);
    signIn.subscribe({
      next: ({ token }) => {
        this.session.start(token);
        void this.router.navigateByUrl(homeFor(this.session.user()));
      },
      error: (error: unknown) => {
        this.saving.set(false);
        if (!showFieldErrors(this.form, fieldErrors(error))) this.failure.set(failureOf(error));
      },
    });
  }
}

function failureOf(error: unknown): string {
  return error instanceof HttpErrorResponse && error.status === 401
    ? WRONG_CREDENTIALS
    : 'You were not signed in. Try again.';
}
