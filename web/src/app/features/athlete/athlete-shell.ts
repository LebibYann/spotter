import { Component } from '@angular/core';
import { RouterOutlet } from '@angular/router';
import { NavItem } from '../../shared/shell/nav-item';
import { AppShell } from '../../shared/shell/shell';

// Material icon paths, 24 px. They show in the phone's bottom bar only.
const TODAY =
  'M17 12h-5v5h5v-5zM16 1v2H8V1H6v2H5c-1.11 0-1.99.9-1.99 2L3 19c0 1.1.89 2 2 2h14c1.1 0 2-.9 2-2V5c0-1.1-.9-2-2-2h-1V1h-2zm3 18H5V8h14v11z';
const MAXES = 'M5 9.2h3V19H5zM10.6 5h2.8v14h-2.8zm5.6 8H19v6h-2.8z';
const COACH =
  'M12 12c2.21 0 4-1.79 4-4s-1.79-4-4-4-4 1.79-4 4 1.79 4 4 4zm0 2c-2.67 0-8 1.34-8 4v2h16v-2c0-2.66-5.33-4-8-4z';

const ITEMS: readonly NavItem[] = [
  { label: 'Today', link: '/athlete', icon: TODAY, exact: true, also: ['/athlete/sessions'] },
  { label: 'Maxes', link: '/athlete/maxes', icon: MAXES },
  // The directory, which also leads to the coach's profile: where an athlete finds, or changes, their coach.
  { label: 'Coach', link: '/athlete/coaches', icon: COACH },
];

/** The athlete's frame: a top bar on a desktop, a bottom bar on a phone. */
@Component({
  imports: [AppShell, RouterOutlet],
  selector: 'app-athlete-shell',
  template: `<app-shell [items]="items"><router-outlet /></app-shell>`,
})
export class AthleteShell {
  protected readonly items = ITEMS;
}
