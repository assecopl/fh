package pl.fhframework.core.security;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;
import org.slf4j.LoggerFactory;
import pl.fhframework.core.security.model.IBusinessRole;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Only the aggregated decision of the authorization manager is a denial. A role that does not grant
 * the permission must not produce a {@code SEC_AUTH_DENIED} line when another role grants it,
 * otherwise every authorized request of a multi-role user floods the security log.
 */
public class CoreAuthorizationManagerDenialLoggingTest {

    private static ListAppender<ILoggingEvent> appender;

    @BeforeClass
    public static void attachAppender() {
        Logger securityLogger = (Logger) LoggerFactory.getLogger(SecurityEventLogger.LOGGER_NAME);
        appender = new ListAppender<>();
        appender.start();
        securityLogger.addAppender(appender);
        securityLogger.setLevel(Level.WARN);
    }

    @Before
    public void setUp() {
        appender.list.clear();
        SecurityEventLogger.clearState();
        SecurityEventLogger.setEnabled(true);
    }

    @Test
    public void doesNotReportDenialWhenAnyRoleGrantsAccess() {
        TestAuthorizationManager manager = new TestAuthorizationManager("Granting role");

        assertTrue(manager.hasPermission(Arrays.asList(role("Other role"), role("Granting role")), Target.class));

        assertTrue(denials().isEmpty());
    }

    @Test
    public void reportsOneDenialWhenNoRoleGrantsAccess() {
        TestAuthorizationManager manager = new TestAuthorizationManager();

        assertFalse(manager.hasPermission(Arrays.asList(role("Role A"), role("Role B")), Target.class));

        List<String> denials = denials();
        assertEquals(1, denials.size());
        assertTrue(denials.get(0).startsWith(SecurityEventLogger.AUTH_DENIED));
        assertTrue(denials.get(0).contains("action=Target"));
        assertTrue(denials.get(0).contains("roles=2"));
    }

    @Test
    public void reportsOneDenialForAnAction() throws Exception {
        TestAuthorizationManager manager = new TestAuthorizationManager();
        Method action = CoreAuthorizationManagerDenialLoggingTest.class.getDeclaredMethod("targetAction");

        assertFalse(manager.hasPermission(Arrays.asList(role("Role A"), role("Role B")), action));

        List<String> denials = denials();
        assertEquals(1, denials.size());
        assertTrue(denials.get(0).contains("action=targetAction"));
    }

    @Test
    public void doesNotReportDenialWhenUserHasNoRoles() {
        TestAuthorizationManager manager = new TestAuthorizationManager();

        assertFalse(manager.hasPermission(Collections.emptyList(), Target.class));

        assertEquals(1, denials().size());
    }

    private static void targetAction() {
    }

    private static List<String> denials() {
        return appender.list.stream()
                .filter(event -> event.getLevel() == Level.WARN)
                .map(ILoggingEvent::getFormattedMessage)
                .filter(message -> message.startsWith(SecurityEventLogger.AUTH_DENIED))
                .collect(Collectors.toList());
    }

    private static IBusinessRole role(String name) {
        return (IBusinessRole) Proxy.newProxyInstance(
                IBusinessRole.class.getClassLoader(),
                new Class<?>[]{IBusinessRole.class},
                (proxy, method, args) -> "getRoleName".equals(method.getName()) ? name : null);
    }

    /** Grants access only to the roles named in the constructor, so the aggregation can be observed. */
    private static final class TestAuthorizationManager extends CoreAuthorizationManager {

        private final Set<String> grantingRoles;

        private TestAuthorizationManager(String... grantingRoles) {
            this.grantingRoles = new HashSet<>(Arrays.asList(grantingRoles));
        }

        @Override
        protected boolean hasPermission(IBusinessRole businessRole, Class clazz) {
            return grantingRoles.contains(businessRole.getRoleName());
        }

        @Override
        protected boolean hasPermission(IBusinessRole businessRole, Method method) {
            return grantingRoles.contains(businessRole.getRoleName());
        }
    }

    private static final class Target {
    }
}
