import { Component, computed, inject } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { RouterLink } from '@angular/router';
import { map, switchMap } from 'rxjs';
import { Today } from '../../core/api/today';
import { AthleteSession, SessionApi } from './athlete-api';
import { CurrentCoach } from './current-coach';
import { StatusChip } from '../../shared/status-chip';
import { VersionBadge } from './version-badge';
import {
  dayLabel,
  describeTarget,
  exerciseName,
  STATUS_CHIPS,
  STATUS_LABELS,
  statusOf,
  weekOf,
} from './session-view';

/** The athlete's home: today's session, then the week with each load the API computed. */
@Component({
  selector: 'app-athlete',
  imports: [CurrentCoach, MatButtonModule, RouterLink, StatusChip, VersionBadge],
  templateUrl: './athlete.html',
  styleUrl: './athlete.scss',
})
export class AthleteHome {
  private readonly sessionApi = inject(SessionApi);
  private readonly today = inject(Today);

  protected readonly statusLabels = STATUS_LABELS;
  protected readonly statusChips = STATUS_CHIPS;
  protected readonly describeTarget = describeTarget;
  protected readonly dayLabel = dayLabel;
  protected readonly statusOf = statusOf;
  protected readonly exerciseName = exerciseName;

  /** Today is the API's date, not the browser's, so both agree on today's session (D44). */
  protected readonly sessions = rxResource({
    stream: () =>
      this.today.date().pipe(
        switchMap((today) => {
          const week = weekOf(today);
          return this.sessionApi
            .sessions(week.from, week.to)
            .pipe(map((sessions) => ({ today, sessions })));
        }),
      ),
  });

  protected readonly todays = computed(() => {
    const home = this.sessions.value();
    return home?.sessions.filter((s) => s.on === home.today) ?? [];
  });

  protected link(session: AthleteSession): string[] {
    return ['sessions', session.id];
  }

  protected query(session: AthleteSession): { on: string } {
    return { on: session.on };
  }
}
