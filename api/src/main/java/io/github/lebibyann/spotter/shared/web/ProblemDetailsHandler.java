package io.github.lebibyann.spotter.shared.web;

import java.util.List;
import java.util.stream.Collectors;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Answers every error as Problem Details (D14). Replaces Spring Boot's default handler only to name
 * the invalid fields, so the front end can mark them.
 */
@RestControllerAdvice
class ProblemDetailsHandler extends ResponseEntityExceptionHandler {

	@Override
	protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		List<InvalidField> fields = ex.getBindingResult().getFieldErrors().stream()
			.map(error -> new InvalidField(error.getField(), error.getDefaultMessage()))
			.toList();
		var body = ex.getBody();
		body.setDetail("Invalid fields: "
			+ fields.stream().map(InvalidField::field).distinct().sorted().collect(Collectors.joining(", ")) + ".");
		body.setProperty("errors", fields);
		return handleExceptionInternal(ex, body, headers, status, request);
	}

	record InvalidField(String field, String message) {
	}

}
