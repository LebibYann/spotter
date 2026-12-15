package io.github.lebibyann.spotter.identity.internal;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Public routes: the caller has no token yet. */
@RestController
@RequestMapping("/api/v1/auth")
class AuthController {

	private final AccountService accounts;

	AuthController(AccountService accounts) {
		this.accounts = accounts;
	}

	@PostMapping("/coaches")
	@ResponseStatus(HttpStatus.CREATED)
	TokenResponse signUp(@Valid @RequestBody SignUpRequest request) {
		return new TokenResponse(accounts.signUpCoach(request.email(), request.password(), request.name()));
	}

	@PostMapping("/athletes")
	@ResponseStatus(HttpStatus.CREATED)
	TokenResponse signUpAthlete(@Valid @RequestBody SignUpRequest request) {
		return new TokenResponse(accounts.signUpAthlete(request.email(), request.password(), request.name()));
	}

	@PostMapping("/sign-in")
	TokenResponse signIn(@Valid @RequestBody SignInRequest request) {
		return new TokenResponse(accounts.signIn(request.email(), request.password()));
	}

	record SignUpRequest(
		@NotBlank @Email String email,
		@NotNull @Size(min = 12) @MaxUtf8Bytes(72) String password,
		@NotBlank String name) {
	}

	record SignInRequest(@NotBlank String email, @NotBlank String password) {
	}

	record TokenResponse(String token) {
	}

}
