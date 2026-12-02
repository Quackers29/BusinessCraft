package com.quackers29.businesscraft.town.viewmodel;

import java.util.function.BooleanSupplier;

/**
 * Decides when a Town Centre rebuilds its view-models. Building them scans entities and every
 * recipe, so it happens only after a change and only while somebody can receive the result. A change
 * made while nobody is around stays due until someone is.
 */
public final class ViewModelPushGate {
    private int pushedRevision = -1;
    private boolean pending;

    /** {@code hasRecipient} is only asked when there is something new to send. */
    public boolean takeDue(boolean fieldsChanged, int revision, BooleanSupplier hasRecipient) {
        pending |= fieldsChanged;
        if (!pending && revision == pushedRevision) {
            return false;
        }
        if (!hasRecipient.getAsBoolean()) {
            return false;
        }
        pending = false;
        pushedRevision = revision;
        return true;
    }
}
