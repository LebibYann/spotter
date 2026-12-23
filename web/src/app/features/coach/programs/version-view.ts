import { Component, computed, inject } from '@angular/core';
import { rxResource, toSignal } from '@angular/core/rxjs-interop';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { map } from 'rxjs';
import { ExerciseApi } from '../exercises/exercise-api';
import { LOAD_TYPE_LABELS, ProgramApi } from './program-api';
import { AppDatePipe } from '../../../shared/app-date.pipe';

/** A published version, read-only: a version is never changed (D6). */
@Component({
  selector: 'app-version-view',
  imports: [AppDatePipe, RouterLink],
  templateUrl: './version-view.html',
  styleUrl: './version-view.scss',
})
export class VersionView {
  private readonly api = inject(ProgramApi);
  private readonly exerciseApi = inject(ExerciseApi);
  private readonly params = toSignal(
    inject(ActivatedRoute).paramMap.pipe(
      map((params) => ({ id: params.get('id') ?? '', number: Number(params.get('number')) })),
    ),
    { requireSync: true },
  );

  protected readonly id = computed(() => this.params().id);
  protected readonly loadTypeLabels = LOAD_TYPE_LABELS;
  protected readonly version = rxResource({
    params: () => this.params(),
    stream: ({ params }) => this.api.version(params.id, params.number),
  });
  private readonly library = rxResource({ stream: () => this.exerciseApi.list('') });
  private readonly names = computed(
    () => new Map((this.library.value() ?? []).map((e) => [e.id, e.name])),
  );

  protected exerciseName(id: string): string {
    return this.names().get(id) ?? 'Unknown exercise';
  }
}
