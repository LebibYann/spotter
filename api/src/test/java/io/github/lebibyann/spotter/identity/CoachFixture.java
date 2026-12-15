package io.github.lebibyann.spotter.identity;

import io.github.lebibyann.spotter.Api;
import io.github.lebibyann.spotter.shared.security.Role;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;

/** Signs up a real coach through the API, so the account name is the one the directory shows. */
record CoachFixture(UUID id, RestClient client) {

	static CoachFixture signUp(Api api, JwtDecoder jwts, String name) {
		var response = api.anonymous().post().uri("/api/v1/auth/coaches")
			.body(Map.of("email", "coach-" + UUID.randomUUID() + "@example.test",
				"password", "correct horse battery", "name", name))
			.retrieve().body(JsonNode.class);
		var id = UUID.fromString(jwts.decode(response.get("token").asString()).getSubject());
		return new CoachFixture(id, api.as(id, Role.COACH));
	}

}
