package io.github.lebibyann.spotter.shared.time;

import jakarta.validation.constraints.NotNull;
import java.time.ZoneId;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** @param zone the one zone in which the API counts days: what today is, for every account (D44) */
@Validated
@ConfigurationProperties("spotter.time")
record TimeProperties(@NotNull ZoneId zone) {
}
