package io.github.lebibyann.spotter.shared.time;

import java.time.Clock;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The clock every module reads. Instants do not depend on its zone; dates do. Every `LocalDate.now(clock)`
 * therefore gives the day in the configured zone, the same day for the API and the web app (D44).
 */
@Configuration
@EnableConfigurationProperties(TimeProperties.class)
class TimeConfig {

	@Bean
	Clock clock(TimeProperties properties) {
		return Clock.system(properties.zone());
	}
}
