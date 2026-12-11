package pl.fhframework.core.security;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.After;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Tests for the security event logger: one line per event with throttling, a summary when the
 * window closes, escalation and a per-code line budget.
 */
public class SecurityEventLoggerTest {

    private static ListAppender<ILoggingEvent> appender;

    private final AtomicLong now = new AtomicLong(0L);

    @BeforeClass
    public static void attachAppender() {
        Logger securityLogger = (Logger) LoggerFactory.getLogger(SecurityEventLogger.LOGGER_NAME);
        appender = new ListAppender<>();
        appender.start();
        securityLogger.addAppender(appender);
        securityLogger.setLevel(Level.DEBUG);
    }

    @Before
    public void setUp() {
        appender.list.clear();
        SecurityEventLogger.clearState();
        SecurityEventLogger.setEnabled(true);
        now.set(0L);
        SecurityEventLogger.setClock(now::get);
    }

    @After
    public void restoreClock() {
        SecurityEventLogger.setClock(System::currentTimeMillis);
    }

    @Test
    public void logsFirstOccurrenceAndAggregatesRepetitions() {
        for (int i = 0; i < 5; i++) {
            SecurityEventLogger.warn(SecurityEventLogger.ACTION_UNAVAILABLE, "user=alice", "action=send");
        }

        List<String> lines = warnLines();
        assertEquals(1, lines.size());
        assertTrue(lines.get(0).startsWith("SEC_ACTION_UNAVAILABLE user=alice action=send"));
        assertFalse(lines.get(0).contains("count="));
    }

    @Test
    public void logsSummaryWhenWindowCloses() {
        SecurityEventLogger.warn(SecurityEventLogger.ACTION_UNAVAILABLE, "user=alice", "action=send");
        now.set(1_000L);
        for (int i = 0; i < 3; i++) {
            SecurityEventLogger.warn(SecurityEventLogger.ACTION_UNAVAILABLE, "user=alice", "action=send");
        }

        now.set(61_000L);
        SecurityEventLogger.warn(SecurityEventLogger.ACTION_UNAVAILABLE, "user=alice", "action=send");

        List<String> lines = warnLines();
        assertEquals(2, lines.size());
        assertTrue(lines.get(1).contains("count=4"));
        assertTrue(lines.get(1).contains("window=60s"));
    }

    @Test
    public void escalatesOnceToSuspectedScriptedUi() {
        for (int i = 0; i < 12; i++) {
            now.set(i * 1_000L);
            SecurityEventLogger.warn(SecurityEventLogger.ACTION_UNAVAILABLE, "user=bob", "action=send");
        }

        List<String> errors = lines(Level.ERROR);
        assertEquals(1, errors.size());
        assertTrue(errors.get(0).startsWith("SEC_SUSPECTED_SCRIPTED_UI code=SEC_ACTION_UNAVAILABLE"));
        assertTrue(errors.get(0).contains("window=300s"));
    }

    @Test
    public void suppressesFloodPerCodeAndReportsIt() {
        for (int i = 0; i < 25; i++) {
            SecurityEventLogger.warn(SecurityEventLogger.CORS_REJECTED, "user=u" + i, "origin=https://evil.example");
        }

        assertEquals(20, warnLines().size());

        now.set(61_000L);
        SecurityEventLogger.warn(SecurityEventLogger.CORS_REJECTED, "user=another", "origin=https://evil.example");

        List<String> lines = warnLines();
        assertTrue(lines.stream().anyMatch(line -> line.startsWith("SEC_EVENT_FLOOD")
                && line.contains("code=SEC_CORS_REJECTED")
                && line.contains("suppressed=5")));
    }

    @Test
    public void logsNothingWhenDisabled() {
        SecurityEventLogger.setEnabled(false);

        SecurityEventLogger.warn(SecurityEventLogger.AUTH_DENIED, "user=carol", "action=delete");

        assertEquals(0, warnLines().size());
    }

    @Test
    public void sanitizesControlCharacters() {
        SecurityEventLogger.warn(SecurityEventLogger.URL_SESSION_ID, "path=/a\nb\r\nc", "method=GET");

        List<String> lines = warnLines();
        assertEquals(1, lines.size());
        assertFalse(lines.get(0).contains("\n"));
        assertFalse(lines.get(0).contains("\r"));
        assertTrue(lines.get(0).contains("path=/a_b__c"));
    }

    private List<String> warnLines() {
        return lines(Level.WARN);
    }

    private List<String> lines(Level level) {
        return appender.list.stream()
                .filter(event -> event.getLevel() == level)
                .map(ILoggingEvent::getFormattedMessage)
                .collect(Collectors.toList());
    }
}
