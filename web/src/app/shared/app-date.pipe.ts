import { Pipe, PipeTransform } from '@angular/core';
import { DateInput, formatDay, formatMoment } from './dates';

/**
 * The app's one date format. `day` (the default) writes a calendar day: "Thu 17 Dec", or "17 Dec 2025"
 * in another year. `moment` writes when something happened: "yesterday evening", or a day and a time.
 */
@Pipe({ name: 'appDate' })
export class AppDatePipe implements PipeTransform {
  transform(
    value: DateInput | null | undefined,
    style: 'day' | 'moment' = 'day',
    now: Date = new Date(),
  ): string {
    if (value == null || value === '') return '';
    return style === 'moment' ? formatMoment(value, now) : formatDay(value, now);
  }
}
