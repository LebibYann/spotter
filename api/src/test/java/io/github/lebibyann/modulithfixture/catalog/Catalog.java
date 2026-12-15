package io.github.lebibyann.modulithfixture.catalog;

import io.github.lebibyann.modulithfixture.billing.internal.Ledger;

/** A planted violation: catalog reaches into billing's internal package. */
public class Catalog {

	Ledger ledger = new Ledger();

}
