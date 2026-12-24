import { Routes } from '@angular/router';
import { PlainShell } from '../../shared/shell/plain-shell';
import { AdminHome } from './admin';

/** The admin's pages. Each feature adds its routes here. */
export const adminRoutes: Routes = [
  {
    path: '',
    component: PlainShell,
    children: [{ path: '', title: 'Admin', component: AdminHome }],
  },
];
