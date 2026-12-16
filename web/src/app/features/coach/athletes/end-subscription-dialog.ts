import { Component, inject } from '@angular/core';
import { MAT_DIALOG_DATA, MatDialogModule } from '@angular/material/dialog';
import { MatButtonModule } from '@angular/material/button';

/** Asks the coach to confirm ending a subscription. It closes with `true` when they confirm. */
@Component({
  selector: 'app-end-subscription-dialog',
  imports: [MatDialogModule, MatButtonModule],
  template: `
    <h2 mat-dialog-title>End the subscription?</h2>
    <mat-dialog-content>
      <p>
        {{ data.athleteName }} keeps their history. You lose access to their plan and their logged
        sessions, and cannot get it back unless they subscribe again.
      </p>
    </mat-dialog-content>
    <mat-dialog-actions>
      <button mat-button type="button" [mat-dialog-close]="false">Keep athlete</button>
      <button mat-flat-button type="button" [mat-dialog-close]="true">End subscription</button>
    </mat-dialog-actions>
  `,
})
export class EndSubscriptionDialog {
  protected readonly data = inject<{ athleteName: string }>(MAT_DIALOG_DATA);
}
