import { Component, DestroyRef, inject, signal } from '@angular/core';
import { rxResource, takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { RouterLink } from '@angular/router';
import { debounceTime, Subject } from 'rxjs';
import { CoachApi } from './coach-api';

const SEARCH_DELAY_MS = 250;

/** The coach directory (D29): search by name or sport, and open a coach's profile. */
@Component({
  selector: 'app-coach-directory',
  imports: [RouterLink, MatButtonModule, MatFormFieldModule, MatInputModule],
  templateUrl: './coach-directory.html',
  styleUrl: './coach-directory.scss',
})
export class CoachDirectory {
  private readonly api = inject(CoachApi);

  protected readonly query = signal('');
  protected readonly page = signal(0);
  protected readonly coaches = rxResource({
    params: () => ({ query: this.query(), page: this.page() }),
    stream: ({ params }) => this.api.search(params.query, params.page),
  });

  private readonly typed = new Subject<string>();

  constructor() {
    this.typed
      .pipe(debounceTime(SEARCH_DELAY_MS), takeUntilDestroyed(inject(DestroyRef)))
      .subscribe((text) => {
        this.query.set(text.trim());
        this.page.set(0);
      });
  }

  protected search(text: string): void {
    this.typed.next(text);
  }

  protected hasNext(found: { page: number; size: number; total: number }): boolean {
    return (found.page + 1) * found.size < found.total;
  }
}
