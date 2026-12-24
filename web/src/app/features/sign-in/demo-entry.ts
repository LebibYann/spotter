import { Component, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { Session } from '../../core/auth/session';
import { AuthApi, SignUpRole } from './auth-api';
import { homeFor } from './role-home';
import { signInFailure } from './server-errors';

interface DemoChoice {
  readonly role: SignUpRole;
  readonly label: string;
  /** What the visitor sees on the other side of the click. */
  readonly shows: string;
}

const CHOICES: readonly DemoChoice[] = [
  { role: 'COACH', label: 'Try as coach', shows: 'Follow three athletes and see who is on track.' },
  {
    role: 'ATHLETE',
    label: 'Try as athlete',
    shows: "Open today's session at the loads worked out for you, and log it.",
  },
];

/**
 * The two one-click demo sign-ins (D39), each saying what it shows. The caller decides whether the demo
 * runs: this renders only where it does, and signs the visitor in as the seeded coach or athlete.
 */
@Component({
  selector: 'app-demo-entry',
  styleUrl: './demo-entry.scss',
  template: `
    <div class="choices" role="group" aria-label="Try the demo">
      @for (choice of choices; track choice.role) {
        <div class="choice" [class.coach]="choice.role === 'COACH'">
          <button
            type="button"
            [disabled]="saving()"
            [attr.aria-describedby]="'demo-shows-' + choice.role"
            (click)="tryAs(choice.role)"
          >
            {{ choice.label }}
          </button>
          <p [id]="'demo-shows-' + choice.role">{{ choice.shows }}</p>
        </div>
      }
    </div>
    @if (failure(); as message) {
      <p class="failure" role="alert">{{ message }}</p>
    }
  `,
})
export class DemoEntry {
  protected readonly choices = CHOICES;
  protected readonly saving = signal(false);
  protected readonly failure = signal<string | null>(null);

  private readonly api = inject(AuthApi);
  private readonly session = inject(Session);
  private readonly router = inject(Router);

  protected tryAs(role: SignUpRole): void {
    this.saving.set(true);
    this.failure.set(null);
    this.api.demoSignIn(role).subscribe({
      next: ({ token }) => {
        this.session.start(token, { demo: true });
        void this.router.navigateByUrl(homeFor(this.session.user()));
      },
      error: (error: unknown) => {
        this.saving.set(false);
        this.failure.set(signInFailure(error));
      },
    });
  }
}
