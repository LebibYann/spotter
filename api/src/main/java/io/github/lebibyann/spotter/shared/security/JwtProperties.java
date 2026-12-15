package io.github.lebibyann.spotter.shared.security;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * @param secret HMAC key for HS256. 32 bytes is the minimum the algorithm accepts. It comes from
 *     the environment, never from the repository.
 * @param lifetime how long a token stays valid
 */
@Validated
@ConfigurationProperties("spotter.jwt")
public record JwtProperties(@NotNull @Size(min = 32) String secret, @NotNull Duration lifetime) {
}
