import { Component, inject, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { RouterLink } from '@angular/router';
import { forkJoin, tap } from 'rxjs';
import { fieldErrors, problemDetail } from '../../../core/api/problem-details';
import { PendingRequests } from '../pending-requests';
import { ProgramApi } from '../programs/program-api';
import { AthletePlanApi } from './athlete-plan-api';
import { SubscriptionApi } from './subscription-api';
import { AppDatePipe } from '../../../shared/app-date.pipe';

/**
 * The coach's pending requests and active athletes, with accept and decline, and a way to assign a
 * published program to some of those athletes from a start date (D30, D31).
 */
@Component({
  selector: 'app-athlete-list',
  imports: [
    AppDatePipe,
    ReactiveFormsModule,
    RouterLink,
    MatButtonModule,
    MatCheckboxModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
  ],
  templateUrl: './athlete-list.html',
  styleUrl: './athlete-list.scss',
})
export class AthleteList {
  private readonly subscriptions = inject(SubscriptionApi);
  private readonly plans = inject(AthletePlanApi);
  private readonly programApi = inject(ProgramApi);
  private readonly pendingRequests = inject(PendingRequests);

  protected readonly roster = rxResource({
    stream: () =>
      forkJoin({
        pending: this.subscriptions.list('PENDING'),
        active: this.subscriptions.list('ACTIVE'),
      }).pipe(
        // The badge on Athletes in the shell follows what this page just read.
        tap(({ pending }) => this.pendingRequests.set(pending.length)),
      ),
  });
  protected readonly programs = rxResource({ stream: () => this.programApi.list() });

  /** The request being answered, so its buttons wait for the answer. */
  protected readonly answering = signal<string | null>(null);
  protected readonly requestFailure = signal<string | null>(null);

  protected readonly assigning = signal(false);
  protected readonly assignOutcome = signal<
    { kind: 'assigned'; count: number } | { kind: 'failed'; message: string } | null
  >(null);
  protected readonly assignForm = inject(FormBuilder).nonNullable.group({
    programId: ['', Validators.required],
    athleteIds: [[] as string[], Validators.required],
    startOn: ['', Validators.required],
  });

  protected respond(id: string, answer: 'accept' | 'decline'): void {
    this.answering.set(id);
    this.requestFailure.set(null);
    const call =
      answer === 'accept' ? this.subscriptions.accept(id) : this.subscriptions.decline(id);
    call.subscribe({
      next: () => {
        this.answering.set(null);
        this.roster.reload();
      },
      error: (error: unknown) => {
        this.answering.set(null);
        this.requestFailure.set(
          problemDetail(
            error,
            `The request was not ${answer === 'accept' ? 'accepted' : 'declined'}. Try again.`,
          ),
        );
        // The request may have been answered elsewhere: show what the API holds now.
        this.roster.reload();
      },
    });
  }

  protected toggleAthlete(athleteId: string, checked: boolean): void {
    const control = this.assignForm.controls.athleteIds;
    const others = control.value.filter((id) => id !== athleteId);
    control.setValue(checked ? [...others, athleteId] : others);
  }

  protected assign(): void {
    if (this.assignForm.invalid) return;
    const { programId, athleteIds, startOn } = this.assignForm.getRawValue();
    this.assigning.set(true);
    this.assignOutcome.set(null);
    this.plans.assign(programId, athleteIds, startOn).subscribe({
      next: ({ assignments }) => {
        this.assigning.set(false);
        this.assignForm.reset();
        this.assignOutcome.set({ kind: 'assigned', count: assignments.length });
      },
      error: (error: unknown) => {
        this.assigning.set(false);
        const invalid = fieldErrors(error)[0]?.message;
        this.assignOutcome.set({
          kind: 'failed',
          message: invalid ?? problemDetail(error, 'The program was not assigned. Try again.'),
        });
      },
    });
  }
}
