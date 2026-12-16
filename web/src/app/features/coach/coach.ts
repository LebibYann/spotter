import { Component } from '@angular/core';
import { RouterLink } from '@angular/router';

/** The coach's landing page. Each feature adds its link here. */
@Component({
  imports: [RouterLink],
  selector: 'app-coach',
  template: `
    <h2>Coach</h2>
    <nav>
      <a routerLink="exercises">Exercises</a>
      <a routerLink="programs">Programs</a>
      <a routerLink="athletes">Athletes</a>
      <a routerLink="settings">Settings</a>
    </nav>
  `,
})
export class CoachHome {}
