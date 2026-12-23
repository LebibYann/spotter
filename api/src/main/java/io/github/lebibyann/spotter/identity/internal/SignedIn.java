package io.github.lebibyann.spotter.identity.internal;

/**
 * What a sign-in, a sign-up or a refresh hands the browser (D43).
 *
 * @param accessToken the short JWT of D24, kept in the page's memory
 * @param refreshToken the opaque token for the cookie
 * @param demo whether the account is a demo account, which signs in again with one click (D39)
 */
record SignedIn(String accessToken, String refreshToken, boolean demo) {
}
