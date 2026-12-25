import { Component, computed, inject, input, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { isoDate } from '../../athlete/session-view';
import { AppDatePipe } from '../../../shared/app-date.pipe';
import { AthleteLogApi } from './athlete-log-api';
import { LoggedSession } from './logged-session';

/** 92 days, both ends included: the most one request takes. */
const DAYS = 92;
/** An athlete can log a session before its planned day, so the latest period reaches a week ahead. */
const DAYS_AHEAD = 7;

function addDays(date: Date, days: number): Date {
  const moved = new Date(date);
  moved.setDate(moved.getDate() + days);
  return moved;
}

/**
 * Everything the athlete logged on the plans this coach assigned, newest first and one period at a
 * time, each session with what was planned beside what was done. Read only.
 */
@Component({
  selector: 'app-athlete-log',
  imports: [AppDatePipe, MatButtonModule, LoggedSession],
  templateUrl: './athlete-log.html',
  styleUrl: './athlete-log.scss',
})
export class AthleteLog {
  readonly athleteId = input.required<string>();

  private readonly api = inject(AthleteLogApi);

  /** How many periods back from the latest one. */
  protected readonly back = signal(0);
  protected readonly period = computed(() => {
    const to = addDays(new Date(), DAYS_AHEAD - this.back() * DAYS);
    return { from: isoDate(addDays(to, 1 - DAYS)), to: isoDate(to) };
  });

  protected readonly sessions = rxResource({
    params: () => ({ athleteId: this.athleteId(), ...this.period() }),
    stream: ({ params }) => this.api.sessions(params.athleteId, params.from, params.to),
  });

  protected readonly logged = computed(() =>
    (this.sessions.hasValue() ? this.sessions.value() : [])
      .flatMap((session) => (session.log ? [{ session, log: session.log }] : []))
      .reverse(),
  );
}
