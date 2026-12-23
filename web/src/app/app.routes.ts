import { Routes } from '@angular/router';
import { requireRole } from './core/auth/role.guard';
import { Home } from './features/home/home';
import { PlainShell } from './shared/shell/plain-shell';

/** One lazy route group per role, each behind its guard. */
export const routes: Routes = [
  {
    path: '',
    component: PlainShell,
    children: [
      { path: '', title: 'Home', component: Home },
      // Lazy: their forms and Material fields would put the initial bundle over its budget.
      {
        path: 'sign-in',
        title: 'Sign in',
        loadComponent: () => import('./features/sign-in/sign-in').then((m) => m.SignIn),
      },
      {
        path: 'sign-up',
        title: 'Sign up',
        loadComponent: () => import('./features/sign-in/sign-up').then((m) => m.SignUp),
      },
    ],
  },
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
