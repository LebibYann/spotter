import { Routes } from '@angular/router';
import { AthleteList } from './athletes/athlete-list';
import { AthletePage } from './athletes/athlete-page';
import { CoachShell } from './coach-shell';
import { ExerciseLibrary } from './exercises/exercise-library';
import { ProgramEditor } from './programs/program-editor';
import { ProgramList } from './programs/program-list';
import { VersionView } from './programs/version-view';
import { CoachSettings } from './settings/coach-settings';

/** The coach's pages, in their shell. Each feature adds its routes here. The coach's home is the athletes page. */
export const coachRoutes: Routes = [
  {
    path: '',
    component: CoachShell,
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'athletes' },
      { path: 'exercises', title: 'Exercises', component: ExerciseLibrary },
      { path: 'programs', title: 'Programs', component: ProgramList },
      { path: 'programs/:id', title: 'Program', component: ProgramEditor },
      { path: 'programs/:id/versions/:number', title: 'Program version', component: VersionView },
      { path: 'athletes', title: 'Athletes', component: AthleteList },
      { path: 'athletes/:id', title: 'Athlete', component: AthletePage },
      { path: 'settings', title: 'Settings', component: CoachSettings },
    ],
  },
];
