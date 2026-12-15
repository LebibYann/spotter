package io.github.lebibyann.spotter.programs.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** A program's frozen state at publication. Nothing changes it once inserted (D6, boundary 5). */
@Entity
@Immutable
@Table(name = "program_version")
class ProgramVersion {

	@Id
	private UUID id;

	@Column(name = "program_id", nullable = false, updatable = false)
	private UUID programId;

	@Column(nullable = false, updatable = false)
	private int number;

	@Column(name = "draft_revision", nullable = false, updatable = false)
	private long draftRevision;

	@Column(name = "published_at", nullable = false, updatable = false)
	private Instant publishedAt;

	@JdbcTypeCode(SqlTypes.JSON)
	@Column(nullable = false, updatable = false)
	private Plan content;

	protected ProgramVersion() {
	}

	ProgramVersion(Program program, int number, Instant publishedAt) {
		this.id = UUID.randomUUID();
		this.programId = program.id();
		this.number = number;
		this.draftRevision = program.revision();
		this.publishedAt = publishedAt;
		this.content = program.draft();
	}

	UUID programId() {
		return programId;
	}

	int number() {
		return number;
	}

	Instant publishedAt() {
		return publishedAt;
	}

	Plan content() {
		return content;
	}

}
