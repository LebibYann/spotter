package io.github.lebibyann.spotter;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.modulith.core.Violations;

class ModularityTests {

	private static final String FIXTURE = "io.github.lebibyann.modulithfixture";

	@Test
	void modulesOnlyUseEachOthersPublicApi() {
		ApplicationModules.of(SpotterApplication.class).verify();
	}

	// A gate that has never been seen to fail is not a gate. The fixture lives in the test sources,
	// which Modulith skips by default, so this check imports every class.
	@Test
	void theCheckRejectsAModuleThatUsesAnotherModulesInternals() {
		ImportOption everything = location -> true;

		assertThatThrownBy(() -> ApplicationModules.of(FIXTURE, everything).verify())
			.isInstanceOf(Violations.class)
			.hasMessageContaining("billing.internal.Ledger");
	}

}
