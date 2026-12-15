package io.github.lebibyann.spotter.shared.security;

import java.time.Clock;
import java.time.Duration;
import java.util.UUID;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;

/** Issues the API's own access tokens (D24). */
public class TokenIssuer {

	static final String ROLE_CLAIM = "role";

	private final JwtEncoder encoder;
	private final Duration lifetime;
	private final Clock clock;

	public TokenIssuer(JwtEncoder encoder, Duration lifetime, Clock clock) {
		this.encoder = encoder;
		this.lifetime = lifetime;
		this.clock = clock;
	}

	public String issue(UUID userId, Role role) {
		var now = clock.instant();
		var claims = JwtClaimsSet.builder()
			.subject(userId.toString())
			.claim(ROLE_CLAIM, role.name())
			.issuedAt(now)
			.expiresAt(now.plus(lifetime))
			.build();
		var header = JwsHeader.with(MacAlgorithm.HS256).build();
		return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
	}

}
