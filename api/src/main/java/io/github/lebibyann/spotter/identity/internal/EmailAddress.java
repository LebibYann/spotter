package io.github.lebibyann.spotter.identity.internal;

import java.util.Locale;

final class EmailAddress {

	private EmailAddress() {
	}

	/** One account per address in any letter case, so the address is stored and looked up in lower case. */
	static String normalize(String email) {
		return email.strip().toLowerCase(Locale.ROOT);
	}

}
