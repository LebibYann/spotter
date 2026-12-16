package io.github.lebibyann.spotter.tracking.internal;

/** Sessions done over sessions planned (R5). */
record Adherence(int done, int planned) {

	static final Adherence NONE = new Adherence(0, 0);

	/** One planned session, done or not. */
	static Adherence of(boolean done) {
		return new Adherence(done ? 1 : 0, 1);
	}

	Adherence plus(Adherence other) {
		return new Adherence(done + other.done, planned + other.planned);
	}

}
