import { APIRequestContext, Browser, expect, Locator, Page, test } from '@playwright/test';
import { mkdirSync } from 'node:fs';
import { join } from 'node:path';

/**
 * Milestone 2, end to end, as docs/ROADMAP.md states its done-when. Every account and every row is
 * created here through the interface; nothing relies on the demo seed. A run suffix keeps reruns on
 * the same database apart.
 */

const run = Date.now().toString(36);
const password = 'journey-password-0001';
const coachName = `Robin Hale ${run}`;
const athletes = {
  byHand: `Sam Ortiz ${run}`,
  autoFirst: `Lee Park ${run}`,
  autoSecond: `Kim Novak ${run}`,
};
const program = `Four-week squat block ${run}`;
const exercise = 'Back Squat';

/** Week n of the program plans the squat at this % of max. Week 2 is the one the coach edits. */
const weekLoads = [80, 82.5, 85, 87.5];
const testedMax = 107;
/** R3: 80 % of 107 kg is 85.6 kg, rounded to the 2.5 kg increment. */
const computedLoad = '85 kg';

/**
 * Today and a week from today, as the API counts days (D44). The machine running the journey may sit in
 * another zone, or past midnight where the API is not yet, so its own date is never used.
 */
async function apiDays(request: APIRequestContext): Promise<{ today: string; nextWeek: string }> {
  const response = await request.get('/api/v1/today');
  expect(response.ok()).toBe(true);
  const { date } = (await response.json()) as { date: string };
  const nextWeek = new Date(`${date}T00:00:00Z`);
  nextWeek.setUTCDate(nextWeek.getUTCDate() + 7);
  return { today: date, nextWeek: nextWeek.toISOString().slice(0, 10) };
}

/** With JOURNEY_FRAMES set to a folder, each step leaves a screenshot there, for the README GIF. */
const frames = process.env['JOURNEY_FRAMES'];
let frame = 0;
async function snap(page: Page): Promise<void> {
  if (!frames) return;
  mkdirSync(frames, { recursive: true });
  await page.screenshot({ path: join(frames, `${String(++frame).padStart(3, '0')}.png`) });
}

async function signUp(browser: Browser, role: 'Coach' | 'Athlete', name: string): Promise<Page> {
  const page = await (await browser.newContext()).newPage();
  await page.goto('/sign-up');
  await page.getByRole('radio', { name: new RegExp(`^${role}`) }).check();
  await page.getByLabel('Name').fill(name);
  await page.getByLabel('Email').fill(`${name.toLowerCase().replaceAll(' ', '.')}@example.test`);
  await page.getByLabel('Password').fill(password);
  await snap(page);
  await page.getByRole('button', { name: 'Create account' }).click();
  await expect(page).toHaveURL(role === 'Coach' ? /\/coach\/athletes$/ : /\/athlete$/);
  return page;
}

async function pick(page: Page, scope: Page | Locator, label: string, option: string): Promise<void> {
  await scope.getByRole('combobox', { name: label }).click();
  await page.getByRole('option', { name: option, exact: true }).click();
}

async function setAutoAccept(coach: Page, on: boolean): Promise<void> {
  await coach.goto('/coach/settings');
  const requests = coach.getByRole('form', { name: 'Requests' });
  await requests.getByRole('checkbox', { name: 'Take subscription requests' }).check();
  await requests
    .getByRole('checkbox', { name: 'Accept requests automatically, up to the maximum' })
    .setChecked(on);
  await requests.getByRole('button', { name: 'Save settings' }).click();
  await expect(requests.getByRole('status')).toHaveText('Settings saved.');
}

async function subscribe(athlete: Page): Promise<void> {
  await athlete.getByRole('link', { name: 'Find a coach' }).click();
  await athlete.getByLabel('Search by name or sport').fill(coachName);
  await athlete.getByRole('link', { name: coachName }).click();
  await athlete.getByRole('button', { name: 'Subscribe' }).click();
}

function plannedSession(page: Page, on: string): Locator {
  return page.getByRole('listitem', { name: `Session of ${on}` });
}

/** The full plan is the last panel of the athlete's page and starts closed. */
async function openPlan(coach: Page): Promise<void> {
  const plan = coach.locator('details.plan');
  if (!(await plan.evaluate((details: HTMLDetailsElement) => details.open))) {
    await plan.locator('summary').click();
  }
}

async function openAthlete(coach: Page, name: string): Promise<void> {
  await coach.goto('/coach/athletes');
  await coach.getByRole('region', { name: 'Active athletes' }).getByRole('link', { name }).click();
  await expect(coach.getByRole('heading', { name, level: 1 })).toBeVisible();
}

test('milestone 2: the coached path', async ({ browser, request }) => {
  const { today, nextWeek } = await apiDays(request);
  let loggedSession = '';
  const coach = await signUp(browser, 'Coach', coachName);

  await test.step('the coach lists themself and builds a four-week program', async () => {
    await coach.goto('/coach/settings');
    const profile = coach.getByRole('form', { name: 'Profile' });
    await profile.getByLabel('Sports').fill('Powerlifting');
    await profile.getByRole('button', { name: 'Save profile' }).click();
    await expect(profile.getByRole('status')).toHaveText('Profile saved.');
    await setAutoAccept(coach, false);

    await coach.goto('/coach/programs');
    await coach.getByRole('button', { name: 'New program' }).click();
    await coach.getByRole('form', { name: 'New program' }).getByLabel('Name').fill(program);
    await coach.getByRole('button', { name: 'Create program' }).click();
    await expect(coach.getByRole('heading', { name: program })).toBeVisible();

    for (const [w, load] of weekLoads.entries()) {
      const week = w + 1;
      await coach.getByRole('button', { name: 'Add week' }).click();
      await coach.getByRole('button', { name: `Add session to week ${week}` }).click();
      const session = coach.getByRole('region', { name: `Session 1 of week ${week}` });
      await pick(coach, session, 'Exercise to add', exercise);
      await session.getByRole('button', { name: `Add exercise to week ${week}, session 1` }).click();
      const planned = session.getByRole('group', { name: exercise });
      await pick(coach, planned, 'Load in', '% of max');
      await planned.getByLabel('Load', { exact: true }).fill(String(load));
    }
    await snap(coach);
    await coach.getByRole('button', { name: 'Save draft' }).click();
    await expect(coach.getByRole('status')).toHaveText('Draft saved.');
    await coach.getByRole('button', { name: 'Publish' }).click();
    await expect(coach.getByRole('status')).toHaveText('Published as version 1.');
    await snap(coach);
  });

  const byHand = await signUp(browser, 'Athlete', athletes.byHand);
  await test.step('one athlete subscribes and the coach accepts by hand', async () => {
    await subscribe(byHand);
    await expect(byHand.getByText('Your request is pending.')).toBeVisible();
    await snap(byHand);

    await coach.goto('/coach/athletes');
    await snap(coach);
    await coach.getByRole('button', { name: `Accept ${athletes.byHand}` }).click();
    await expect(
      coach.getByRole('region', { name: 'Active athletes' }).getByRole('link', { name: athletes.byHand }),
    ).toBeVisible();
  });

  await test.step('two athletes subscribe and are accepted automatically', async () => {
    await setAutoAccept(coach, true);
    for (const name of [athletes.autoFirst, athletes.autoSecond]) {
      const athlete = await signUp(browser, 'Athlete', name);
      await subscribe(athlete);
      await expect(athlete.getByText(`You are coached by ${coachName}.`)).toBeVisible();
      await snap(athlete);
      await athlete.context().close();
    }
  });

  await test.step('the coach assigns the program to the three', async () => {
    await coach.goto('/coach/athletes');
    const assign = coach.getByRole('region', { name: 'Assign a program' });
    await pick(coach, assign, 'Program', `${program} (version 1)`);
    for (const name of Object.values(athletes)) {
      await assign.getByRole('checkbox', { name }).check();
    }
    await assign.getByLabel('Start date').fill(today);
    await snap(coach);
    await assign.getByRole('button', { name: 'Assign program' }).click();
    await expect(assign.getByRole('status')).toHaveText('Assigned to 3 athletes.');
  });

  await test.step('an edit by hand survives version 2', async () => {
    await openAthlete(coach, athletes.autoFirst);
    await openPlan(coach);
    const edited = plannedSession(coach, nextWeek);
    await edited.getByRole('button', { name: `Edit session of ${nextWeek}` }).click();
    const planned = edited.getByRole('group', { name: exercise });
    await planned.getByLabel('Reps').fill('3');
    await planned.getByLabel('Load', { exact: true }).fill('90');
    await edited.getByRole('button', { name: 'Save session' }).click();
    await expect(edited.getByText('Edited by hand')).toBeVisible();

    await coach.goto('/coach/programs');
    await coach.getByRole('link', { name: program }).click();
    const week2 = coach.getByRole('region', { name: 'Session 1 of week 2' });
    await week2.getByRole('group', { name: exercise }).getByLabel('Load', { exact: true }).fill('83');
    await coach.getByRole('button', { name: 'Save draft' }).click();
    await expect(coach.getByRole('status')).toHaveText('Draft saved.');
    await coach.getByRole('button', { name: 'Publish' }).click();
    await expect(coach.getByRole('status')).toHaveText('Published as version 2.');

    // R2: the athlete who was not edited moves to version 2; the edited session stays as edited.
    await openAthlete(coach, athletes.autoSecond);
    await expect(coach.locator('.meta')).toContainText('version 2');
    await openPlan(coach);
    await expect(plannedSession(coach, nextWeek)).toContainText('3 × 5, rest 120 s, 83 % of max');

    await openAthlete(coach, athletes.autoFirst);
    await openPlan(coach);
    const kept = plannedSession(coach, nextWeek);
    await expect(kept).toContainText('Edited by hand');
    await expect(kept).toContainText('3 × 3, rest 120 s, 90 % of max');
    await snap(coach);
  });

  await test.step('an athlete logs today with the load computed from their max', async () => {
    await byHand.goto('/athlete/maxes');
    await byHand.getByLabel('Exercise').selectOption({ label: exercise });
    await byHand.getByLabel('Max (kg)').fill(String(testedMax));
    await byHand.getByLabel('Tested on').fill(today);
    await byHand.getByRole('button', { name: 'Record max' }).click();
    await expect(byHand.getByRole('status')).toHaveText('Your max is recorded.');

    await byHand.goto('/athlete');
    const todays = byHand.getByRole('article', { name: 'Today’s session, week 1 session 1' });
    await expect(todays).toContainText(`${computedLoad} (80% of max)`);
    await snap(byHand);
    await todays.getByRole('link', { name: 'Log this session' }).click();

    for (const set of [1, 2, 3]) {
      await expect(byHand.getByLabel(`${exercise} set ${set} kg`)).toHaveValue(computedLoad.split(' ')[0]);
      await byHand.getByLabel(`${exercise} set ${set} RPE`).fill('8');
    }
    await snap(byHand);
    await byHand.getByRole('button', { name: 'Save session' }).click();
    await expect(byHand.getByRole('status')).toBeVisible();
    loggedSession = byHand.url();
  });

  await test.step('the coach sees adherence', async () => {
    await openAthlete(coach, athletes.byHand);
    const adherence = coach.locator('app-athlete-adherence');
    await expect(adherence).toContainText('1 of 1 sessions done so far');
    await expect(adherence.locator('.cell[data-kind="done"]')).toHaveCount(1);
    await expect(adherence.locator('.cell[data-kind="missed"]')).toHaveCount(0);
    await snap(coach);
  });

  await test.step('the athlete ends the subscription, keeps their history, the coach loses access', async () => {
    const athletePage = coach.url();
    await byHand.goto('/athlete');
    const yourCoach = byHand.getByRole('region', { name: 'Your coach' });
    await yourCoach.getByRole('button', { name: 'End subscription' }).click();
    await yourCoach
      .getByRole('group', { name: 'End subscription' })
      .getByRole('button', { name: 'End subscription' })
      .click();
    await expect(yourCoach).toContainText('You have no coach yet.');

    await byHand.goto(loggedSession);
    for (const set of [1, 2, 3]) {
      await expect(byHand.getByLabel(`${exercise} set ${set} kg`)).toHaveValue(computedLoad.split(' ')[0]);
      await expect(byHand.getByLabel(`${exercise} set ${set} RPE`)).toHaveValue('8');
    }
    await snap(byHand);

    await coach.goto(athletePage);
    await expect(coach.getByRole('alert')).toContainText('This athlete is not one of your active athletes.');
    await coach.goto('/coach/athletes');
    await expect(coach.getByRole('region', { name: 'Active athletes' })).not.toContainText(athletes.byHand);
    await snap(coach);
  });
});

test('a user stays signed in across a reload and a new tab, until they sign out (D43)', async ({
  browser,
}) => {
  const name = `Ari Lund ${run}`;
  const coach = await signUp(browser, 'Coach', name);
  // The menu button is named after the user, so it also shows who is signed in.
  const menu = (page: Page) => page.getByRole('button', { name: `${name}, Coach` });

  await coach.reload();
  await expect(coach).toHaveURL(/\/coach\/athletes$/);
  await expect(menu(coach)).toBeVisible();

  const secondTab = await coach.context().newPage();
  await secondTab.goto('/coach/settings');
  await expect(secondTab).toHaveURL(/\/coach\/settings$/);

  // Both tabs start at once with the same refresh cookie: neither is signed out.
  await Promise.all([coach.reload(), secondTab.reload()]);
  await expect(menu(coach)).toBeVisible();
  await expect(menu(secondTab)).toBeVisible();

  const signedOut = coach.waitForResponse('**/api/v1/auth/sign-out');
  await menu(coach).click();
  await coach.getByRole('menuitem', { name: 'Sign out' }).click();
  await expect(coach).toHaveURL(/\/sign-in$/);
  expect((await signedOut).status()).toBe(204);
  await secondTab.reload();
  await expect(secondTab.getByRole('link', { name: 'Sign in' })).toBeVisible();
  await coach.context().close();
});
