import { Component, inject } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatToolbarModule } from '@angular/material/toolbar';
import { Router, RouterLink, RouterOutlet } from '@angular/router';
import { Session } from './core/auth/session';

@Component({
  imports: [MatButtonModule, MatToolbarModule, RouterLink, RouterOutlet],
  selector: 'app-root',
  styleUrl: './app.scss',
  template: `
    <mat-toolbar>
      <a routerLink="/">spotter</a>
      <span class="spacer"></span>
      @if (session.user()) {
        <button mat-button type="button" (click)="signOut()">Sign out</button>
      } @else {
        <a mat-button routerLink="/sign-in">Sign in</a>
        <a mat-button routerLink="/sign-up">Sign up</a>
      }
    </mat-toolbar>
    <main><router-outlet /></main>
  `,
})
export class App {
  protected readonly session = inject(Session);
  private readonly router = inject(Router);

  protected signOut(): void {
    this.session.end();
    void this.router.navigateByUrl('/sign-in');
  }
}
