import { DOCUMENT } from '@angular/common';
import { Component, inject } from '@angular/core';
import { RouterOutlet } from '@angular/router';

/**
 * The root: a skip link, then whichever shell the route picks. Each shell draws the navigation and its
 * own `main`, which the skip link moves focus to.
 */
@Component({
  imports: [RouterOutlet],
  selector: 'app-root',
  styleUrl: './app.scss',
  template: `
    <a class="skip-link" href="#main" (click)="skipToContent($event)">Skip to content</a>
    <router-outlet />
  `,
})
export class App {
  private readonly document = inject(DOCUMENT);

  /** A plain `#main` link would leave the route, because the page has a `<base href="/">`. */
  protected skipToContent(event: Event): void {
    event.preventDefault();
    this.document.getElementById('main')?.focus();
  }
}
