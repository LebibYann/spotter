import { Routes } from '@angular/router';
import { AthleteHome } from './athlete';
import { CoachDirectory } from './coach-directory';
import { CoachProfilePage } from './coach-profile';
import { MaxesPage } from './maxes/maxes-page';
import { SessionPage } from './sessions/session-page';

/** The athlete's pages. Each feature adds its routes here. */
export const athleteRoutes: Routes = [
  { path: '', component: AthleteHome },
  { path: 'sessions/:id', component: SessionPage },
  { path: 'maxes', component: MaxesPage },
  { path: 'coaches', component: CoachDirectory },
  { path: 'coaches/:id', component: CoachProfilePage },
];
