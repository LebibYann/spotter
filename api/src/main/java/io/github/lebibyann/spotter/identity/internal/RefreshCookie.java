package io.github.lebibyann.spotter.identity.internal;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

/**
 * The cookie that carries the refresh token (D43). The page's scripts cannot read it, it is sent only
 * to the auth routes, and never with a request another site starts.
 */
@Component
class RefreshCookie {

	static final String NAME = "spotter_refresh";
	static final String PATH = "/api/v1/auth";

	private final RefreshTokenProperties properties;

	RefreshCookie(RefreshTokenProperties properties) {
		this.properties = properties;
	}

	/** The answer to a sign-in, a sign-up or a refresh: the access token, and the refresh token in the cookie. */
	ResponseEntity<TokenResponse> answer(HttpStatus status, SignedIn signedIn) {
		return ResponseEntity.status(status)
			.header(HttpHeaders.SET_COOKIE, carrying(signedIn.refreshToken()))
			.body(new TokenResponse(signedIn.accessToken(), signedIn.demo()));
	}

	private String carrying(String refreshToken) {
		return builder(refreshToken).maxAge(properties.lifetime()).build().toString();
	}

	String cleared() {
		return builder("").maxAge(0).build().toString();
	}

	private static ResponseCookie.ResponseCookieBuilder builder(String value) {
		return ResponseCookie.from(NAME, value).path(PATH).httpOnly(true).secure(true).sameSite("Strict");
	}

	/** @param demo whether the account is a demo account, which signs in again with one click (D39) */
	record TokenResponse(String token, boolean demo) {
	}

}
