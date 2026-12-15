import { Routes } from '@angular/router';
import { CoachHome } from './coach';
import { ExerciseLibrary } from './exercises/exercise-library';
import { ProgramEditor } from './programs/program-editor';
import { ProgramList } from './programs/program-list';
import { VersionView } from './programs/version-view';

/** The coach's pages. Each feature adds its routes here. */
export const coachRoutes: Routes = [
  { path: '', component: CoachHome },
  { path: 'exercises', component: ExerciseLibrary },
  { path: 'programs', component: ProgramList },
  { path: 'programs/:id', component: ProgramEditor },
  { path: 'programs/:id/versions/:number', component: VersionView },
];
