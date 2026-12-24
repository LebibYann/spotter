import { Component } from '@angular/core';
import { RouterOutlet } from '@angular/router';
import { AppShell } from './shell';

/** The frame for pages without navigation: the public pages, and the admin's until it has its own. */
@Component({
  imports: [AppShell, RouterOutlet],
  selector: 'app-plain-shell',
  template: `<app-shell><router-outlet /></app-shell>`,
})
export class PlainShell {}
