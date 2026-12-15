package io.github.lebibyann.spotter.exercises.internal;

import io.github.lebibyann.spotter.exercises.ExerciseType;
import io.github.lebibyann.spotter.shared.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/exercises")
class ExerciseController {

	private final ExerciseLibrary library;

	ExerciseController(ExerciseLibrary library) {
		this.library = library;
	}

	@GetMapping
	List<ExerciseResponse> list(CurrentUser me, @RequestParam(defaultValue = "") String query) {
		return library.list(me, query).stream().map(ExerciseResponse::of).toList();
	}

	@PostMapping
	ResponseEntity<Created> create(CurrentUser me, @Valid @RequestBody ExerciseRequest request) {
		var id = library.create(me, request.name().strip(), request.type());
		return ResponseEntity.created(URI.create("/api/v1/exercises/" + id)).body(new Created(id));
	}

	@PutMapping("/{id}")
	ExerciseResponse update(CurrentUser me, @PathVariable UUID id, @Valid @RequestBody ExerciseRequest request) {
		return ExerciseResponse.of(library.update(me, id, request.name().strip(), request.type()));
	}

	@DeleteMapping("/{id}")
	ResponseEntity<Void> delete(CurrentUser me, @PathVariable UUID id) {
		library.delete(me, id);
		return ResponseEntity.noContent().build();
	}

	record ExerciseRequest(@NotBlank @Size(max = 100) String name, @NotNull ExerciseType type) {
	}

	record Created(UUID id) {
	}

	/** {@code shared} tells the front end which exercises it may offer to change. */
	record ExerciseResponse(UUID id, String name, ExerciseType type, boolean shared) {

		static ExerciseResponse of(Exercise exercise) {
			var view = exercise.view();
			return new ExerciseResponse(view.id(), view.name(), view.type(), exercise.shared());
		}

	}

}
