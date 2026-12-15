package io.github.lebibyann.spotter.shared.security;

import java.util.UUID;

/**
 * The authenticated caller. A controller method takes it as a parameter; no other code reads the
 * security context. Ownership checks (R1) start from {@link #id()}.
 */
public record CurrentUser(UUID id, Role role) {
}
