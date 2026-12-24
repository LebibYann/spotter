import { provideHttpClient, withInterceptors } from '@angular/common/http';
import {
  ApplicationConfig,
  inject,
  provideAppInitializer,
  provideBrowserGlobalErrorListeners,
} from '@angular/core';
import { MAT_FORM_FIELD_DEFAULT_OPTIONS } from '@angular/material/form-field';
import { provideRouter, TitleStrategy } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { routes } from './app.routes';
import { authInterceptor } from './core/auth/auth.interceptor';
import { Reauthentication } from './core/auth/reauthentication';
import { RefreshToken } from './core/auth/refresh-token';
import { AppTitleStrategy } from './core/title/app-title-strategy';
import { SignInAgain } from './features/sign-in/sign-in-again';

export const appConfig: ApplicationConfig = {
  providers: [
    provideBrowserGlobalErrorListeners(),
    provideRouter(routes),
    { provide: TitleStrategy, useClass: AppTitleStrategy },
    provideHttpClient(withInterceptors([authInterceptor])),
    // One form field style: outlined, everywhere.
    { provide: MAT_FORM_FIELD_DEFAULT_OPTIONS, useValue: { appearance: 'outline' } },
    { provide: Reauthentication, useClass: SignInAgain },
    // The access token lives in memory only (D43): a new tab or a reload signs in again from the refresh
    // cookie before the first route is guarded.
    provideAppInitializer(() => firstValueFrom(inject(RefreshToken).refresh())),
  ],
};
