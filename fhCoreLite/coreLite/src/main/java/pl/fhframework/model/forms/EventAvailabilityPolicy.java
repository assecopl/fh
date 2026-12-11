package pl.fhframework.model.forms;

/**
 * Availability rule for form events received from the client.
 *
 * EDIT accepts every event. VIEW and DEFECTED behaviour depends on the
 * {@code fh.actions.enforceAvailability} flag:
 * <ul>
 *   <li>flag off (backward compatible) - only modification events are rejected,</li>
 *   <li>flag on - HIDDEN and DEFECTED accept nothing, VIEW keeps non-modification events
 *       (e.g. {@code onClick} on a read-only label, {@code onTabChange}).</li>
 * </ul>
 */
public final class EventAvailabilityPolicy {

    private EventAvailabilityPolicy() {
    }

    public static boolean isAllowed(AccessibilityEnum availability, boolean modificationEvent, boolean enforceAvailability) {
        if (AccessibilityEnum.EDIT == availability) {
            return true;
        }
        if (!enforceAvailability) {
            return !modificationEvent;
        }
        return AccessibilityEnum.VIEW == availability && !modificationEvent;
    }
}
