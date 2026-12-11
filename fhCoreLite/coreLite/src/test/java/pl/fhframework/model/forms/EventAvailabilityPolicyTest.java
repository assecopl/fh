package pl.fhframework.model.forms;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Availability rule for client events - covers the acceptance scenarios of F-1.
 */
public class EventAvailabilityPolicyTest {

    private static final boolean MODIFICATION = true;
    private static final boolean NON_MODIFICATION = false;

    @Test
    public void editAcceptsEveryEvent() {
        assertTrue(EventAvailabilityPolicy.isAllowed(AccessibilityEnum.EDIT, MODIFICATION, true));
        assertTrue(EventAvailabilityPolicy.isAllowed(AccessibilityEnum.EDIT, NON_MODIFICATION, true));
        assertTrue(EventAvailabilityPolicy.isAllowed(AccessibilityEnum.EDIT, MODIFICATION, false));
    }

    @Test
    public void hiddenRejectsClickWhenEnforced() {
        assertFalse(EventAvailabilityPolicy.isAllowed(AccessibilityEnum.HIDDEN, NON_MODIFICATION, true));
    }

    @Test
    public void hiddenRejectsModificationWhenEnforced() {
        assertFalse(EventAvailabilityPolicy.isAllowed(AccessibilityEnum.HIDDEN, MODIFICATION, true));
        assertFalse(EventAvailabilityPolicy.isAllowed(AccessibilityEnum.DEFECTED, MODIFICATION, true));
        assertFalse(EventAvailabilityPolicy.isAllowed(AccessibilityEnum.DEFECTED, NON_MODIFICATION, true));
    }

    @Test
    public void viewKeepsNonModificationEventWhenEnforced() {
        assertTrue(EventAvailabilityPolicy.isAllowed(AccessibilityEnum.VIEW, NON_MODIFICATION, true));
    }

    @Test
    public void viewRejectsModificationEventWhenEnforced() {
        assertFalse(EventAvailabilityPolicy.isAllowed(AccessibilityEnum.VIEW, MODIFICATION, true));
    }

    @Test
    public void withoutEnforcementOnlyModificationEventsAreRejected() {
        assertTrue(EventAvailabilityPolicy.isAllowed(AccessibilityEnum.HIDDEN, NON_MODIFICATION, false));
        assertTrue(EventAvailabilityPolicy.isAllowed(AccessibilityEnum.VIEW, NON_MODIFICATION, false));
        assertFalse(EventAvailabilityPolicy.isAllowed(AccessibilityEnum.VIEW, MODIFICATION, false));
        assertFalse(EventAvailabilityPolicy.isAllowed(AccessibilityEnum.HIDDEN, MODIFICATION, false));
    }
}
