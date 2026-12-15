/**
 * The shared kernel every module may use: the caller's identity, error responses and API docs.
 * It holds no business rule.
 */
@ApplicationModule(type = ApplicationModule.Type.OPEN)
package io.github.lebibyann.spotter.shared;

import org.springframework.modulith.ApplicationModule;
