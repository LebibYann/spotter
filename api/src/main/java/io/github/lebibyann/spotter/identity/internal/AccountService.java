package io.github.lebibyann.spotter.identity.internal;

import io.github.lebibyann.spotter.identity.AccountView;
import io.github.lebibyann.spotter.identity.Accounts;
import io.github.lebibyann.spotter.shared.security.TokenIssuer;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.ErrorResponseException;

@Service
class AccountService implements Accounts {

	private final AccountRepository accounts;
	private final PasswordEncoder passwords;
	private final TokenIssuer tokens;
	/**
	 * Checked against when the email is unknown, so an unknown email costs one hash comparison like a
	 * wrong password, and the response time does not reveal which addresses have an account.
	 */
	private final String unknownAccountHash;

	AccountService(AccountRepository accounts, PasswordEncoder passwords, TokenIssuer tokens) {
		this.accounts = accounts;
		this.passwords = passwords;
		this.tokens = tokens;
		this.unknownAccountHash = passwords.encode(UUID.randomUUID().toString());
	}

	/** @return a token for the new coach */
	String signUpCoach(String email, String password, String name) {
		return signUp(Account::coach, email, password, name);
	}

	/** @return a token for the new athlete, who has no coach until a subscription starts (D30) */
	String signUpAthlete(String email, String password, String name) {
		return signUp(Account::athlete, email, password, name);
	}

	private String signUp(AccountFactory factory, String email, String password, String name) {
		var address = EmailAddress.normalize(email);
		if (accounts.existsByEmail(address)) {
			throw emailTaken();
		}
		try {
			var account = accounts.saveAndFlush(factory.create(address, passwords.encode(password), name.strip()));
			return tokens.issue(account.id(), account.role());
		}
		catch (DataIntegrityViolationException raceLost) {
			// Another sign-up with the same address committed between the check and the insert.
			throw emailTaken();
		}
	}

	/** @return a token for the account, whatever its role */
	String signIn(String email, String password) {
		var account = accounts.findByEmail(EmailAddress.normalize(email));
		var hash = account.map(Account::passwordHash).orElse(unknownAccountHash);
		// A demo account is signed in only by the demo sign-in (D41), whatever password is sent.
		if (!passwords.matches(password, hash) || account.isEmpty() || account.get().isDemo()) {
			throw problem(HttpStatus.UNAUTHORIZED, "The email or the password is wrong.");
		}
		return tokens.issue(account.get().id(), account.get().role());
	}

	@Override
	public Optional<AccountView> find(UUID id) {
		return accounts.findById(id).map(Account::view);
	}

	@FunctionalInterface
	private interface AccountFactory {

		Account create(String email, String passwordHash, String name);

	}

	private static ErrorResponseException emailTaken() {
		return problem(HttpStatus.CONFLICT, "An account already uses this email.");
	}

	private static ErrorResponseException problem(HttpStatus status, String detail) {
		return new ErrorResponseException(status, ProblemDetail.forStatusAndDetail(status, detail), null);
	}

}
