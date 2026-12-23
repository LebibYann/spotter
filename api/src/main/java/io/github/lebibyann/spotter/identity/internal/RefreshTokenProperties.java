package io.github.lebibyann.spotter.identity.internal;

import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * @param lifetime how long a refresh token stays valid after its issue
 * @param reuseGrace how long after its rotation a token still earns a successor instead of revoking its
 *     family, so that two tabs refreshing at once both stay signed in (D43)
 */
@Validated
@ConfigurationProperties("spotter.refresh")
record RefreshTokenProperties(@NotNull Duration lifetime, @NotNull Duration reuseGrace) {
}
