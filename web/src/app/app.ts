import { Component } from '@angular/core';
import { MatToolbarModule } from '@angular/material/toolbar';
import { RouterLink, RouterOutlet } from '@angular/router';

@Component({
  imports: [MatToolbarModule, RouterLink, RouterOutlet],
  selector: 'app-root',
  styleUrl: './app.scss',
  template: `
    <mat-toolbar>
      <a routerLink="/">spotter</a>
    </mat-toolbar>
    <main><router-outlet /></main>
  `,
})
export class App {}
