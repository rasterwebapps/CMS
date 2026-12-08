package com.cms.model.enums;

import java.util.EnumSet;
import java.util.Set;

/**
 * Lifecycle state machine for deferred negotiable instruments (CHEQUE, DEMAND_DRAFT)
 * tracked in {@code payment_instruments}.
 */
public enum PaymentInstrumentStatus {
    RECEIVED,
    PENDING_PEER_HANDOVER,
    IN_SETTLEMENT,
    IN_TRANSIT,
    ACKNOWLEDGED,
    BANK_DEPOSITED,
    CLEARED,
    BOUNCED,
    CANCELLED_RETURNED;

    /** Statuses where the instrument is active and still awaiting bank realization. */
    public static final Set<PaymentInstrumentStatus> ACTIVE_IN_CLEARANCE = EnumSet.of(
        RECEIVED,
        PENDING_PEER_HANDOVER,
        IN_SETTLEMENT,
        IN_TRANSIT,
        ACKNOWLEDGED,
        BANK_DEPOSITED
    );

    /** Statuses where an instrument can still be cancelled/returned before bank deposit. */
    public static final Set<PaymentInstrumentStatus> CANCELLABLE = EnumSet.of(
        RECEIVED,
        ACKNOWLEDGED
    );

    /** Terminal statuses that do not block duplicate instrument re-entry. */
    public static final Set<PaymentInstrumentStatus> REJECTED_TERMINAL = EnumSet.of(
        BOUNCED,
        CANCELLED_RETURNED
    );

    public boolean isActiveInClearance() {
        return ACTIVE_IN_CLEARANCE.contains(this);
    }

    public boolean isCancellable() {
        return CANCELLABLE.contains(this);
    }
}
