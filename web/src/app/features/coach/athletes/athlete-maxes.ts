import { Component, computed, inject, input } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { MaxEntry } from '../../athlete/athlete-api';
import { AppDatePipe } from '../../../shared/app-date.pipe';
import { AthleteLogApi } from './athlete-log-api';

const SOURCE_LABELS: Record<MaxEntry['source'], string> = {
  TESTED: 'Tested',
  ESTIMATED: 'Estimated from a set',
};

/** All the maxes of an athlete the coach follows: the current one of each exercise, with its history. Read only. */
@Component({
  selector: 'app-athlete-maxes',
  imports: [AppDatePipe],
  templateUrl: './athlete-maxes.html',
  styleUrl: './athlete-maxes.scss',
})
export class AthleteMaxes {
  readonly athleteId = input.required<string>();
  readonly exerciseNames = input.required<ReadonlyMap<string, string>>();

  private readonly api = inject(AthleteLogApi);
  protected readonly sourceLabels = SOURCE_LABELS;

  protected readonly maxes = rxResource({
    params: () => this.athleteId(),
    stream: ({ params }) => this.api.maxes(params),
  });

  protected readonly currentMaxes = computed(() => {
    if (!this.maxes.hasValue()) return [];
    const { current, history } = this.maxes.value();
    return current
      .map((max) => ({
        max,
        name: this.exerciseNames().get(max.exerciseId) ?? 'Unknown exercise',
        history: history.filter((entry) => entry.exerciseId === max.exerciseId),
      }))
      .sort((a, b) => a.name.localeCompare(b.name));
  });
}
