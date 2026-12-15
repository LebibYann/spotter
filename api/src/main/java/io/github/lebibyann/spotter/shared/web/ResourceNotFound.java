package io.github.lebibyann.spotter.shared.web;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

/**
 * Answers 404 as a Problem Details response. Throw it both when a resource does not exist and when
 * it belongs to someone else, so a caller cannot tell the two apart (R1).
 */
public class ResourceNotFound extends ErrorResponseException {

	public ResourceNotFound() {
		super(HttpStatus.NOT_FOUND);
	}

}
