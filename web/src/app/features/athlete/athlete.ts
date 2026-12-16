import { Component, computed, inject } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { RouterLink } from '@angular/router';
import { AthleteSession, SessionApi } from './athlete-api';
import { CurrentCoach } from './current-coach';
import { VersionBadge } from './version-badge';
import { exerciseLabel, ExerciseNames } from './exercise-names';
import { dayLabel, describeTarget, isoDate, STATUS_LABELS, statusOf, weekOf } from './session-view';

/** The athlete's home: today's session, then the week with each load the API computed. */
@Component({
  selector: 'app-athlete',
  imports: [CurrentCoach, MatButtonModule, RouterLink, VersionBadge],
  templateUrl: './athlete.html',
  styleUrl: './athlete.scss',
})
export class AthleteHome {
  private readonly sessionApi = inject(SessionApi);
  private readonly exerciseNames = inject(ExerciseNames);

  protected readonly statusLabels = STATUS_LABELS;
  protected readonly describeTarget = describeTarget;
  protected readonly dayLabel = dayLabel;
  protected readonly statusOf = statusOf;
  protected readonly label = exerciseLabel;

  protected readonly today = isoDate(new Date());
  private readonly week = weekOf(new Date());

  protected readonly sessions = rxResource({
    stream: () => this.sessionApi.sessions(this.week.from, this.week.to),
  });
  protected readonly names = rxResource({ stream: () => this.exerciseNames.load() });

  protected readonly todays = computed(
    () => this.sessions.value()?.filter((s) => s.on === this.today) ?? [],
  );
  protected readonly upcoming = computed(
    () => this.sessions.value()?.filter((s) => s.on !== this.today) ?? [],
  );

  protected link(session: AthleteSession): string[] {
    return ['sessions', session.id];
  }

  protected query(session: AthleteSession): { on: string } {
    return { on: session.on };
  }
}
