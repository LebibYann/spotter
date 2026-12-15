package io.github.lebibyann.spotter.identity.internal;

import io.github.lebibyann.spotter.identity.CoachSettingsView;
import io.github.lebibyann.spotter.identity.internal.CoachDirectory.CoachProfile;
import io.github.lebibyann.spotter.shared.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The calling coach's own profile and settings. The route has no id, so it cannot name another coach (R1). */
@RestController
@RequestMapping("/api/v1/coach")
class CoachController {

	private final CoachDirectory directory;

	CoachController(CoachDirectory directory) {
		this.directory = directory;
	}

	@GetMapping("/profile")
	CoachProfile profile(CurrentUser me) {
		return directory.profileOf(me);
	}

	@PutMapping("/profile")
	CoachProfile saveProfile(CurrentUser me, @Valid @RequestBody ProfileRequest request) {
		return directory.saveProfile(me, request.bio(), request.sports());
	}

	@GetMapping("/settings")
	CoachSettingsView settings(CurrentUser me) {
		return directory.settingsOf(me);
	}

	@PutMapping("/settings")
	CoachSettingsView saveSettings(CurrentUser me, @Valid @RequestBody SettingsRequest request) {
		return directory.saveSettings(me, new CoachSettingsView(request.maxAthletes(), request.autoAccept(),
			request.acceptsSubscriptions(), request.acceptsExternalReviews()));
	}

	record ProfileRequest(
		@NotNull @Size(max = 2000) String bio,
		@NotNull @Size(max = 10) List<@NotBlank @Size(max = 50) String> sports) {
	}

	/** A missing {@code maxAthletes} means no limit, like an explicit null. */
	record SettingsRequest(
		@Min(1) Integer maxAthletes,
		@NotNull Boolean autoAccept,
		@NotNull Boolean acceptsSubscriptions,
		@NotNull Boolean acceptsExternalReviews) {
	}

}
