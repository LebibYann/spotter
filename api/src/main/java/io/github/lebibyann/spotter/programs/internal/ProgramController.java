package io.github.lebibyann.spotter.programs.internal;

import io.github.lebibyann.spotter.programs.internal.Plan.Week;
import io.github.lebibyann.spotter.shared.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Versions are created and read here, never changed: no PUT, PATCH or DELETE on them (boundary 5). */
@RestController
@RequestMapping("/api/v1/programs")
class ProgramController {

	private final ProgramService programs;

	ProgramController(ProgramService programs) {
		this.programs = programs;
	}

	@PostMapping
	ResponseEntity<Created> create(CurrentUser me, @Valid @RequestBody NewProgram request) {
		var id = programs.create(me, request.name().strip());
		return ResponseEntity.created(URI.create("/api/v1/programs/" + id)).body(new Created(id));
	}

	@GetMapping
	List<ProgramSummary> list(CurrentUser me) {
		return programs.list(me).stream().map(ProgramSummary::of).toList();
	}

	@GetMapping("/{id}")
	ProgramDetail get(CurrentUser me, @PathVariable UUID id) {
		var program = programs.get(me, id);
		var versions = programs.versions(me, id).stream().map(VersionSummary::of).toList();
		return new ProgramDetail(program.id(), program.name(), Status.of(!versions.isEmpty()), Draft.of(program),
			versions);
	}

	@PutMapping("/{id}/draft")
	Draft replaceDraft(CurrentUser me, @PathVariable UUID id, @Valid @RequestBody Draft request) {
		return Draft.of(programs.replaceDraft(me, id, request.revision(), new Plan(request.weeks())));
	}

	@PostMapping("/{id}/versions")
	ResponseEntity<VersionDetail> publish(CurrentUser me, @PathVariable UUID id) {
		var version = programs.publish(me, id);
		return ResponseEntity.created(URI.create("/api/v1/programs/" + id + "/versions/" + version.number()))
			.body(VersionDetail.of(version));
	}

	@GetMapping("/{id}/versions/{number}")
	VersionDetail version(CurrentUser me, @PathVariable UUID id, @PathVariable int number) {
		return VersionDetail.of(programs.version(me, id, number));
	}

	record NewProgram(@NotBlank @Size(max = 100) String name) {
	}

	record Created(UUID id) {
	}

	/** Archived arrives with a later issue. */
	enum Status {
		DRAFT, PUBLISHED;

		static Status of(boolean published) {
			return published ? PUBLISHED : DRAFT;
		}
	}

	/** {@code latestVersion} is null until the first publication. */
	record ProgramSummary(UUID id, String name, Status status, Integer latestVersion) {

		static ProgramSummary of(ProgramRepository.Summary summary) {
			return new ProgramSummary(summary.id(), summary.name(), Status.of(summary.latestVersion() != null),
				summary.latestVersion());
		}

	}

	/** The draft as read, and as written back with the revision it was read at. */
	record Draft(@NotNull Long revision, @NotNull @Size(max = 52) List<@NotNull @Valid Week> weeks) {

		static Draft of(Program program) {
			return new Draft(program.revision(), program.draft().weeks());
		}

	}

	record ProgramDetail(UUID id, String name, Status status, Draft draft, List<VersionSummary> versions) {
	}

	record VersionSummary(int number, Instant publishedAt) {

		static VersionSummary of(ProgramVersion version) {
			return new VersionSummary(version.number(), version.publishedAt());
		}

	}

	record VersionDetail(int number, Instant publishedAt, List<Week> weeks) {

		static VersionDetail of(ProgramVersion version) {
			return new VersionDetail(version.number(), version.publishedAt(), version.content().weeks());
		}

	}

}
