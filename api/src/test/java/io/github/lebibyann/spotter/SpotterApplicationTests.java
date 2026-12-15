package io.github.lebibyann.spotter;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;

@IntegrationTest
class SpotterApplicationTests {

	@Autowired
	private Api api;

	@Test
	void healthIsPublicAndUpWithTheDatabaseReachable() {
		var response = api.anonymous().get().uri("/actuator/health").retrieve().toEntity(String.class);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(response.getBody()).contains("\"status\":\"UP\"").contains("\"db\"");
	}

	@Test
	void apiDocsArePublic() {
		var response = api.anonymous().get().uri("/v3/api-docs").retrieve().toEntity(String.class);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(response.getBody()).contains("\"bearer\"");
	}

}
