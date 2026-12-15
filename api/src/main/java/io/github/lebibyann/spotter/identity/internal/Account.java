package io.github.lebibyann.spotter.identity.internal;

import io.github.lebibyann.spotter.identity.AccountView;
import io.github.lebibyann.spotter.shared.security.Role;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.util.UUID;

@Entity
class Account {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	private String email;

	@Column(name = "password_hash")
	private String passwordHash;

	private String name;

	@Enumerated(EnumType.STRING)
	private Role role;

	protected Account() {
	}

	private Account(String email, String passwordHash, String name, Role role) {
		this.email = email;
		this.passwordHash = passwordHash;
		this.name = name;
		this.role = role;
	}

	/** @param email already normalized by {@link EmailAddress#normalize(String)} */
	static Account coach(String email, String passwordHash, String name) {
		return new Account(email, passwordHash, name, Role.COACH);
	}

	/** @param email already normalized by {@link EmailAddress#normalize(String)} */
	static Account athlete(String email, String passwordHash, String name) {
		return new Account(email, passwordHash, name, Role.ATHLETE);
	}

	UUID id() {
		return id;
	}

	Role role() {
		return role;
	}

	String passwordHash() {
		return passwordHash;
	}

	AccountView view() {
		return new AccountView(id, email, name, role);
	}

}
