package io.github.lebibyann.spotter.programs.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** One coach's program and its draft. The published versions are {@link ProgramVersion} rows. */
@Entity
@Table(name = "program")
class Program {

	@Id
	private UUID id;

	@Column(name = "coach_id", nullable = false, updatable = false)
	private UUID coachId;

	@Column(nullable = false)
	private String name;

	// Hibernate raises it on every change and refuses a write made from an older read.
	@Version
	private long revision;

	@JdbcTypeCode(SqlTypes.JSON)
	@Column(nullable = false)
	private Plan draft;

	protected Program() {
	}

	Program(UUID coachId, String name) {
		this.id = UUID.randomUUID();
		this.coachId = coachId;
		this.name = name;
		this.draft = Plan.EMPTY;
	}

	UUID id() {
		return id;
	}

	String name() {
		return name;
	}

	long revision() {
		return revision;
	}

	Plan draft() {
		return draft;
	}

	void replaceDraft(Plan draft) {
		this.draft = draft;
	}

}
