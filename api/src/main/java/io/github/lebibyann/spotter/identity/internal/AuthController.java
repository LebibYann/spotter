package io.github.lebibyann.spotter.identity.internal;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public routes: the caller has no access token yet, or one that expired. Each sign-in answers an
 * access token and sets the refresh cookie (D43).
 */
@RestController
@RequestMapping(RefreshCookie.PATH)
class AuthController {

	private final AccountService accounts;
	private final RefreshTokens refreshTokens;
	private final RefreshCookie cookie;

	AuthController(AccountService accounts, RefreshTokens refreshTokens, RefreshCookie cookie) {
		this.accounts = accounts;
		this.refreshTokens = refreshTokens;
		this.cookie = cookie;
	}

	@PostMapping("/coaches")
	ResponseEntity<RefreshCookie.TokenResponse> signUp(@Valid @RequestBody SignUpRequest request) {
		return cookie.answer(HttpStatus.CREATED, accounts.signUpCoach(request.email(), request.password(), request.name()));
	}

	@PostMapping("/athletes")
	ResponseEntity<RefreshCookie.TokenResponse> signUpAthlete(@Valid @RequestBody SignUpRequest request) {
		return cookie.answer(HttpStatus.CREATED, accounts.signUpAthlete(request.email(), request.password(), request.name()));
	}

	@PostMapping("/sign-in")
	ResponseEntity<RefreshCookie.TokenResponse> signIn(@Valid @RequestBody SignInRequest request) {
		return cookie.answer(HttpStatus.OK, accounts.signIn(request.email(), request.password()));
	}

	/** Trades the refresh cookie for a new access token and a new cookie. */
	@PostMapping("/refresh")
	ResponseEntity<?> refresh(@CookieValue(name = RefreshCookie.NAME, required = false) String refreshToken) {
		var signedIn = refreshToken == null || refreshToken.isEmpty() ? null
				: refreshTokens.rotate(refreshToken).orElse(null);
		if (signedIn == null) {
			return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
				.header(HttpHeaders.SET_COOKIE, cookie.cleared())
				.contentType(MediaType.APPLICATION_PROBLEM_JSON)
				.body(ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, "Sign in again."));
		}
		return cookie.answer(HttpStatus.OK, signedIn);
	}

	/** Revokes the cookie's family and clears the cookie. Succeeds whether or not a cookie came. */
	@PostMapping("/sign-out")
	ResponseEntity<Void> signOut(@CookieValue(name = RefreshCookie.NAME, required = false) String refreshToken) {
		if (refreshToken != null && !refreshToken.isEmpty()) {
			refreshTokens.signOut(refreshToken);
		}
		return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, cookie.cleared()).build();
	}

	record SignUpRequest(
		@NotBlank @Email String email,
		@NotNull @Size(min = 12) @MaxUtf8Bytes(72) String password,
		@NotBlank String name) {
	}

	record SignInRequest(@NotBlank String email, @NotBlank String password) {
	}

}
