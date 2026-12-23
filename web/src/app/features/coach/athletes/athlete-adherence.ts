import { Component, inject, input } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { AdherenceApi } from './adherence-api';
import { AppDatePipe } from '../../../shared/app-date.pipe';

/** What names a cycle to the coach: the program assigned and the date of its first session. */
export interface CycleName {
  program: string;
  from: string;
}

/** The athlete's adherence to the plans this coach assigned, per cycle and per week (R5). */
@Component({
  selector: 'app-athlete-adherence',
  imports: [AppDatePipe],
  templateUrl: './athlete-adherence.html',
  styleUrl: './athlete-adherence.scss',
})
export class AthleteAdherence {
  readonly athleteId = input.required<string>();
  /** By assignment id. */
  readonly cycleNames = input.required<ReadonlyMap<string, CycleName>>();

  private readonly api = inject(AdherenceApi);
  protected readonly cycles = rxResource({
    params: () => this.athleteId(),
    stream: ({ params }) => this.api.cycles(params),
  });
}
