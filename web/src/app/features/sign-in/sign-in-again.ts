import { Component, inject, Injectable, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import {
  MAT_DIALOG_DATA,
  MatDialog,
  MatDialogModule,
  MatDialogRef,
} from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { Router } from '@angular/router';
import { finalize, map, Observable, shareReplay } from 'rxjs';
import { fieldErrors } from '../../core/api/problem-details';
import { Reauthentication, ReauthOutcome } from '../../core/auth/reauthentication';
import { Session, SessionUser } from '../../core/auth/session';
import { AuthApi, SignUpRole, TokenResponse } from './auth-api';
import { homeFor } from './role-home';
import { showFieldErrors, signInFailure } from './server-errors';

/** Who signed out: the user whose token expired, and whether they are a demo account. */
export interface SignInAgainData {
  user: SessionUser;
  demo: boolean;
}

/**
 * Signs in again over the page whose request the API refused. The same account closes it with `SAME`,
 * so the request is sent once more. Another account leaves the page for its own home (`OTHER`).
 */
@Component({
  selector: 'app-sign-in-again',
  imports: [
    ReactiveFormsModule,
    MatButtonModule,
    MatDialogModule,
    MatFormFieldModule,
    MatInputModule,
  ],
  template: `
    <h2 mat-dialog-title>Sign in again</h2>
    <form [formGroup]="form" (ngSubmit)="submit()">
      <mat-dialog-content>
        <p>
          Your sign-in expired. Sign in again to carry on where you were: nothing on this page is
          lost.
        </p>
        @if (demoRole; as role) {
          <button
            mat-flat-button
            type="button"
            [disabled]="saving()"
            (click)="continueAsDemo(role)"
          >
            Continue as the demo {{ role === 'COACH' ? 'coach' : 'athlete' }}
          </button>
        } @else {
          <mat-form-field>
            <mat-label>Email</mat-label>
            <input matInput type="email" formControlName="email" autocomplete="email" />
            @if (form.controls.email.errors?.['server']; as message) {
              <mat-error>{{ message }}</mat-error>
            }
          </mat-form-field>
          <mat-form-field>
            <mat-label>Password</mat-label>
            <input
              matInput
              type="password"
              formControlName="password"
              autocomplete="current-password"
            />
            @if (form.controls.password.errors?.['server']; as message) {
              <mat-error>{{ message }}</mat-error>
            }
          </mat-form-field>
        }
        @if (failure(); as message) {
          <p class="failure" role="alert">{{ message }}</p>
        }
      </mat-dialog-content>
      <mat-dialog-actions>
        <button mat-button type="button" [mat-dialog-close]="'CANCELLED'">Cancel</button>
        @if (!demoRole) {
          <button mat-flat-button type="submit" [disabled]="saving()">Sign in</button>
        }
      </mat-dialog-actions>
    </form>
  `,
})
export class SignInAgainDialog {
  private readonly data = inject<SignInAgainData>(MAT_DIALOG_DATA);
  private readonly dialog = inject<MatDialogRef<SignInAgainDialog, ReauthOutcome>>(MatDialogRef);
  private readonly api = inject(AuthApi);
  private readonly session = inject(Session);
  private readonly router = inject(Router);

  protected readonly saving = signal(false);
  protected readonly failure = signal<string | null>(null);
  protected readonly form = inject(FormBuilder).nonNullable.group({ email: '', password: '' });
  /** A demo account has no password anyone knows: it signs in again with one click (D39). */
  protected readonly demoRole: SignUpRole | null =
    this.data.demo && this.data.user.role !== 'ADMIN' ? this.data.user.role : null;

  protected submit(): void {
    this.signIn(this.api.signIn(this.form.getRawValue()), false);
  }

  protected continueAsDemo(role: SignUpRole): void {
    this.signIn(this.api.demoSignIn(role), true);
  }

  private signIn(request: Observable<TokenResponse>, demo: boolean): void {
    this.saving.set(true);
    this.failure.set(null);
    request.subscribe({
      next: ({ token }) => {
        this.session.start(token, { demo });
        const user = this.session.user();
        if (user?.id === this.data.user.id) {
          this.dialog.close('SAME');
          return;
        }
        this.dialog.close('OTHER');
        void this.router.navigateByUrl(homeFor(user));
      },
      error: (error: unknown) => {
        this.saving.set(false);
        if (!showFieldErrors(this.form, fieldErrors(error))) this.failure.set(signInFailure(error));
      },
    });
  }
}

/** Opens one dialog however many requests the API refuses at once, and tells each how it ended. */
@Injectable()
export class SignInAgain extends Reauthentication {
  private readonly dialogs = inject(MatDialog);
  private readonly session = inject(Session);
  private open: Observable<ReauthOutcome> | null = null;

  signInAgain(user: SessionUser): Observable<ReauthOutcome> {
    this.open ??= this.dialogs
      .open<SignInAgainDialog, SignInAgainData, ReauthOutcome>(SignInAgainDialog, {
        data: { user, demo: this.session.demo() },
        disableClose: true,
      })
      .afterClosed()
      .pipe(
        map((outcome) => outcome ?? 'CANCELLED'),
        finalize(() => (this.open = null)),
        shareReplay(1),
      );
    return this.open;
  }
}
