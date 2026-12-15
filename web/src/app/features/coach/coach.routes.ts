import { Routes } from '@angular/router';
import { CoachHome } from './coach';
import { ExerciseLibrary } from './exercises/exercise-library';

/** The coach's pages. Each feature adds its routes here. */
export const coachRoutes: Routes = [
  { path: '', component: CoachHome },
  { path: 'exercises', component: ExerciseLibrary },
];
