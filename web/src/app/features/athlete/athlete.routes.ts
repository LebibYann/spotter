import { Routes } from '@angular/router';
import { AthleteHome } from './athlete';
import { MaxesPage } from './maxes/maxes-page';
import { SessionPage } from './sessions/session-page';

/** The athlete's pages. Each feature adds its routes here. */
export const athleteRoutes: Routes = [
  { path: '', component: AthleteHome },
  { path: 'sessions/:id', component: SessionPage },
  { path: 'maxes', component: MaxesPage },
];
