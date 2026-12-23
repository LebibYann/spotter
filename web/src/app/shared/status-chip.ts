import { Component, computed, input } from '@angular/core';

/** What a status says: done, still to do, missed, or moved to a new version (D38). */
export type ChipStatus = 'done' | 'todo' | 'missed' | 'updated';

const LABELS: Record<ChipStatus, string> = {
  done: 'Done',
  todo: 'To do',
  missed: 'Missed',
  updated: 'Updated',
};

/**
 * A status chip. Each status has its own colour, its own icon and a label, so no status relies on
 * colour alone. Pass `label` to say it in the page's words, such as "Logged".
 */
@Component({
  selector: 'app-status-chip',
  template: `
    <span class="chip" [attr.data-status]="status()">
      <svg viewBox="0 0 24 24" width="16" height="16" aria-hidden="true" focusable="false">
        @switch (status()) {
          @case ('done') {
            <path d="M9 16.17 4.83 12l-1.42 1.41L9 19 21 7l-1.41-1.41z" fill="currentColor" />
          }
          @case ('todo') {
            <circle cx="12" cy="12" r="7" fill="none" stroke="currentColor" stroke-width="2" />
          }
          @case ('missed') {
            <path
              d="M19 6.41 17.59 5 12 10.59 6.41 5 5 6.41 10.59 12 5 17.59 6.41 19 12 13.41 17.59 19 19 17.59 13.41 12z"
              fill="currentColor"
            />
          }
          @case ('updated') {
            <path d="m4 12 1.41 1.41L11 7.83V20h2V7.83l5.58 5.59L20 12l-8-8z" fill="currentColor" />
          }
        }
      </svg>
      {{ text() }}
    </span>
  `,
  styles: `
    .chip {
      display: inline-flex;
      align-items: center;
      gap: var(--s1);
      padding: 0.125rem var(--s2) 0.125rem 0.375rem;
      border: 1px solid currentColor;
      border-radius: var(--mat-sys-corner-full);
      font: var(--mat-sys-label-medium);
      white-space: nowrap;
    }

    [data-status='done'] {
      background: var(--done-tint);
      color: var(--done);
    }

    [data-status='todo'] {
      background: var(--surface);
      color: var(--iron);
    }

    [data-status='missed'] {
      background: var(--missed-tint);
      color: var(--missed);
    }

    [data-status='updated'] {
      background: var(--brand-tint);
      color: var(--brand);
    }
  `,
})
export class StatusChip {
  readonly status = input.required<ChipStatus>();
  readonly label = input<string>();

  protected readonly text = computed(() => this.label() ?? LABELS[this.status()]);
}
