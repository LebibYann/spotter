import { Routes } from '@angular/router';
import { AthleteHome } from './athlete';
import { AthleteShell } from './athlete-shell';
import { CoachDirectory } from './coach-directory';
import { CoachProfilePage } from './coach-profile';
import { MaxesPage } from './maxes/maxes-page';
import { SessionPage } from './sessions/session-page';

/** The athlete's pages, in their shell. Each feature adds its routes here. */
export const athleteRoutes: Routes = [
  {
    path: '',
    component: AthleteShell,
    children: [
      { path: '', title: 'Today', component: AthleteHome },
      { path: 'sessions/:id', title: 'Session', component: SessionPage },
      { path: 'maxes', title: 'Maxes', component: MaxesPage },
      { path: 'coaches', title: 'Find a coach', component: CoachDirectory },
      { path: 'coaches/:id', title: 'Coach profile', component: CoachProfilePage },
    ],
  },
];
