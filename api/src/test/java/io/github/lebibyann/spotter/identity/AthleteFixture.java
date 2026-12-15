package io.github.lebibyann.spotter.identity;

import io.github.lebibyann.spotter.Api;
import io.github.lebibyann.spotter.shared.security.Role;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;

/** Signs up a real athlete through the API, so the account exists and has a name. */
record AthleteFixture(UUID id, RestClient client) {

	static AthleteFixture signUp(Api api, JwtDecoder jwts, String name) {
		var response = api.anonymous().post().uri("/api/v1/auth/athletes")
			.body(Map.of("email", "athlete-" + UUID.randomUUID() + "@example.test",
				"password", "correct horse battery", "name", name))
			.retrieve().body(JsonNode.class);
		var id = UUID.fromString(jwts.decode(response.get("token").asString()).getSubject());
		return new AthleteFixture(id, api.as(id, Role.ATHLETE));
	}

}
