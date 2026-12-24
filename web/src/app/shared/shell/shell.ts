import { Component, computed, inject, input } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { NavigationEnd, Router, RouterLink } from '@angular/router';
import { filter, map } from 'rxjs';
import { Session } from '../../core/auth/session';
import { homeFor } from '../../features/sign-in/role-home';
import { isCurrent, NavItem } from './nav-item';
import { UserMenu } from './user-menu';

/**
 * The frame around every page: the brand, the main navigation, the user menu and the page's `main`.
 *
 * A `rail` is the coach's: a dark column on the left of a desktop. A `top` bar is everyone else's. On a
 * phone both put the navigation in a bar at the bottom of the screen and keep the brand and the user menu
 * in a bar at the top. Content goes in the default slot; the target of the skip link is its `main`.
 */
@Component({
  selector: 'app-shell',
  imports: [MatButtonModule, RouterLink, UserMenu],
  styleUrl: './shell.scss',
  host: { '[class.rail]': "layout() === 'rail'", '[class.has-nav]': 'items().length > 0' },
  template: `
    <header>
      <a class="brand" [routerLink]="home()">spotter</a>
      @if (items().length > 0) {
        <nav aria-label="Main">
          <ul>
            @for (item of items(); track item.link) {
              @let current = isCurrent(item, path());
              <li>
                <a
                  class="item"
                  [routerLink]="item.link"
                  [class.current]="current"
                  [attr.aria-current]="current ? 'page' : null"
                >
                  <svg
                    viewBox="0 0 24 24"
                    width="24"
                    height="24"
                    aria-hidden="true"
                    focusable="false"
                  >
                    <path [attr.d]="item.icon" fill="currentColor" />
                  </svg>
                  <span class="label">{{ item.label }}</span>
                  @if (item.badge; as badge) {
                    @if (badge.count > 0) {
                      <span class="badge" aria-hidden="true">{{ badge.count }}</span>
                      <span class="visually-hidden">
                        , {{ badge.count }} {{ badge.count === 1 ? badge.singular : badge.plural }}
                      </span>
                    }
                  }
                </a>
              </li>
            }
          </ul>
        </nav>
      }
      <div class="account">
        @if (session.user()) {
          <app-user-menu />
        } @else {
          <a mat-button routerLink="/sign-in">Sign in</a>
          <a mat-button routerLink="/sign-up">Sign up</a>
        }
      </div>
    </header>
    <main id="main" tabindex="-1">
      <ng-content />
    </main>
  `,
})
export class AppShell {
  protected readonly session = inject(Session);
  private readonly router = inject(Router);

  readonly items = input<readonly NavItem[]>([]);
  readonly layout = input<'rail' | 'top'>('top');

  protected readonly isCurrent = isCurrent;
  protected readonly home = computed(() => homeFor(this.session.user()));

  /** The current path, without its query or fragment. */
  protected readonly path = toSignal(
    this.router.events.pipe(
      filter((event) => event instanceof NavigationEnd),
      map(() => pathOf(this.router.url)),
    ),
    { initialValue: pathOf(this.router.url) },
  );
}

function pathOf(url: string): string {
  return url.split(/[?#]/)[0];
}
