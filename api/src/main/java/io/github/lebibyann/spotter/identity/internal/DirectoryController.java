package io.github.lebibyann.spotter.identity.internal;

import io.github.lebibyann.spotter.identity.internal.CoachDirectory.CoachProfile;
import io.github.lebibyann.spotter.identity.internal.CoachDirectory.Paged;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The coach directory, open to every signed-in user (D29). */
@RestController
@RequestMapping("/api/v1/coaches")
class DirectoryController {

	private final CoachDirectory directory;

	DirectoryController(CoachDirectory directory) {
		this.directory = directory;
	}

	@GetMapping
	Paged<CoachProfile> search(
			@RequestParam(defaultValue = "") String query,
			@RequestParam(defaultValue = "") String sport,
			@RequestParam(defaultValue = "0") @Min(0) int page,
			@RequestParam(defaultValue = "20") @Min(1) @Max(50) int size) {
		return directory.search(query, sport, page, size);
	}

	@GetMapping("/{id}")
	CoachProfile coach(@PathVariable UUID id) {
		return directory.profile(id);
	}

}
