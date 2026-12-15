import { Routes } from '@angular/router';
import { requireRole } from './core/auth/role.guard';
import { Home } from './features/home/home';
import { SignIn } from './features/sign-in/sign-in';
import { SignUp } from './features/sign-in/sign-up';

/** One lazy route group per role, each behind its guard. */
export const routes: Routes = [
  { path: '', component: Home },
  { path: 'sign-in', component: SignIn },
  { path: 'sign-up', component: SignUp },
  {
    path: 'coach',
    canActivate: [requireRole('COACH')],
    loadChildren: () => import('./features/coach/coach.routes').then((m) => m.coachRoutes),
  },
  {
    path: 'athlete',
    canActivate: [requireRole('ATHLETE')],
    loadChildren: () => import('./features/athlete/athlete.routes').then((m) => m.athleteRoutes),
  },
  {
    path: 'admin',
    canActivate: [requireRole('ADMIN')],
    loadChildren: () => import('./features/admin/admin.routes').then((m) => m.adminRoutes),
  },
  { path: '**', redirectTo: '' },
];
