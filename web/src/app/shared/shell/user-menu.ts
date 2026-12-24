import { Component, computed, inject } from '@angular/core';
import { MatMenuModule } from '@angular/material/menu';
import { Router } from '@angular/router';
import { CurrentAccount } from '../../core/auth/current-account';
import { RefreshToken } from '../../core/auth/refresh-token';
import { Role, Session } from '../../core/auth/session';
import { DraftStore } from '../../features/athlete/sessions/draft-store';

const ROLE_LABELS: Record<Role, string> = { COACH: 'Coach', ATHLETE: 'Athlete', ADMIN: 'Admin' };

/**
 * Who is signed in, and Sign out. The trigger names the user and the role; the menu repeats them, says
 * "Demo account" where it applies, and offers Sign out.
 */
@Component({
  selector: 'app-user-menu',
  imports: [MatMenuModule],
  styleUrl: './user-menu.scss',
  template: `
    @if (role(); as role) {
      <button type="button" class="trigger" [matMenuTriggerFor]="menu" [attr.aria-label]="label()">
        <span class="avatar" aria-hidden="true">{{ initials() }}</span>
        <span class="who" aria-hidden="true">
          <span class="name">{{ name() ?? role }}</span>
          @if (name()) {
            <span class="role">{{ role }}</span>
          }
        </span>
      </button>
      <mat-menu #menu="matMenu" class="user-menu-panel">
        <div class="identity" role="presentation">
          @if (name(); as name) {
            <span class="name">{{ name }}</span>
          }
          <span class="role">{{ role }}</span>
          @if (session.demo()) {
            <span class="demo">Demo account</span>
          }
        </div>
        <button mat-menu-item type="button" (click)="signOut()">Sign out</button>
      </mat-menu>
    }
  `,
})
export class UserMenu {
  protected readonly session = inject(Session);
  private readonly account = inject(CurrentAccount);
  private readonly refreshToken = inject(RefreshToken);
  private readonly router = inject(Router);
  private readonly drafts = inject(DraftStore);

  protected readonly name = this.account.name;
  protected readonly role = computed(() => {
    const user = this.session.user();
    return user ? ROLE_LABELS[user.role] : null;
  });

  /** The button's accessible name starts with the words it shows. */
  protected readonly label = computed(() =>
    [this.name(), this.role(), this.session.demo() ? 'demo account' : null]
      .filter(Boolean)
      .join(', '),
  );

  protected readonly initials = computed(() => {
    const words = (this.name() ?? this.role() ?? '').split(/\s+/).filter(Boolean);
    return words
      .slice(0, 2)
      .map((word) => word[0].toUpperCase())
      .join('');
  });

  protected signOut(): void {
    const user = this.session.user();
    if (user) this.drafts.clearAthlete(user.id);
    this.refreshToken.signOut();
    void this.router.navigateByUrl('/sign-in');
  }
}
