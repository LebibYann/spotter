import { Route } from '@angular/router';
import { routes } from './app.routes';
import { adminRoutes } from './features/admin/admin.routes';
import { athleteRoutes } from './features/athlete/athlete.routes';
import { coachRoutes } from './features/coach/coach.routes';

/** Every route that shows a page, with the path it sits at. */
function pages(list: Route[], parent = ''): { path: string; route: Route }[] {
  return list.flatMap((route) => {
    const path = [parent, route.path].filter(Boolean).join('/');
    if (route.children) return pages(route.children, path);
    return route.redirectTo === undefined && !route.loadChildren ? [{ path, route }] : [];
  });
}

describe('routes', () => {
  const all = [
    ...pages(routes),
    ...pages(coachRoutes, 'coach'),
    ...pages(athleteRoutes, 'athlete'),
    ...pages(adminRoutes, 'admin'),
  ];

  it('covers the public pages and every page of each role', () => {
    expect(all.map((p) => p.path)).toEqual(
      expect.arrayContaining([
        '',
        'sign-in',
        'sign-up',
        'coach/athletes',
        'coach/settings',
        'athlete',
        'athlete/maxes',
        'admin',
      ]),
    );
  });

  it('gives every page its own title', () => {
    for (const { path, route } of all) {
      expect(route.title, `the page at "${path}"`).toEqual(expect.any(String));
    }
    const titles = all.map((p) => p.route.title);
    // Two pages may share a title only when they are the same page for the user, such as a coach's home.
    expect(new Set(titles).size).toBe(titles.length);
  });

  it('sends the coach home to the athletes page', () => {
    const [shell] = coachRoutes;

    expect(shell.children![0]).toMatchObject({
      path: '',
      pathMatch: 'full',
      redirectTo: 'athletes',
    });
  });
});
