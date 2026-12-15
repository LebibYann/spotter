package io.github.lebibyann.spotter.identity;

import io.github.lebibyann.spotter.shared.security.Role;
import java.util.UUID;

/** What another module may know about an account. Never the password. */
public record AccountView(UUID id, String email, String name, Role role) {
}
