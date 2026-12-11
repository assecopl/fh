package pl.fhframework.core.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.LongSupplier;

/**
 * Single entry point for security events ({@code SEC_*}) raised by the framework.
 *
 * Every event is written as one WARN line to the {@code SECURITY} logger, without a stack trace and
 * without request payloads - only identifiers and counters. Details belong to DEBUG.
 *
 * Aggregation rules (enforced here, shared by all codes):
 * <ul>
 *   <li>key = code + user/IP + action/formId,</li>
 *   <li>the first occurrence in a 60 s window is logged, later ones only increase the counter,</li>
 *   <li>when the window closes and the counter is greater than 1, one summary line carries
 *       {@code count=<n> window=60s},</li>
 *   <li>reaching the escalation threshold for a key within 5 minutes logs one
 *       {@code SEC_SUSPECTED_SCRIPTED_UI} ERROR per window,</li>
 *   <li>at most {@value #MAX_LINES_PER_CODE} WARN lines per code per window; the excess is
 *       summarised as {@code SEC_EVENT_FLOOD},</li>
 *   <li>aggregation keys are kept in a bounded LRU map.</li>
 * </ul>
 *
 * The class is a static facade on purpose: most call sites (use case container, socket handling)
 * are plain objects, not Spring beans.
 */
@Component
public class SecurityEventLogger {

    public static final String LOGGER_NAME = "SECURITY";

    public static final String ACTION_UNAVAILABLE = "SEC_ACTION_UNAVAILABLE";
    public static final String WS_ORIGIN_REJECTED = "SEC_WS_ORIGIN_REJECTED";
    public static final String WS_NO_ORIGIN = "SEC_WS_NO_ORIGIN";
    public static final String WS_ORIGINS_WILDCARD = "SEC_WS_ORIGINS_WILDCARD";
    public static final String AUTH_DENIED = "SEC_AUTH_DENIED";
    public static final String CORS_REJECTED = "SEC_CORS_REJECTED";
    public static final String UC_NOT_ALLOWED = "SEC_UC_NOT_ALLOWED";
    public static final String URL_SESSION_ID = "SEC_URL_SESSION_ID";
    public static final String EVENT_FLOOD = "SEC_EVENT_FLOOD";
    public static final String SUSPECTED_SCRIPTED_UI = "SEC_SUSPECTED_SCRIPTED_UI";

    private static final Logger SECURITY = LoggerFactory.getLogger(LOGGER_NAME);
    private static final Logger log = LoggerFactory.getLogger(SecurityEventLogger.class);

    private static final long WINDOW_MS = 60_000L;
    private static final long ESCALATION_WINDOW_MS = 300_000L;
    private static final int DEFAULT_ESCALATION_THRESHOLD = 100;
    /** Same-subject denials of these codes escalate earlier: they are the scripted-UI signals. */
    private static final int SCRIPTED_UI_ESCALATION_THRESHOLD = 10;
    private static final int MAX_LINES_PER_CODE = 20;
    private static final int MAX_KEYS = 10_000;
    private static final int MAX_FIELD_VALUE_LENGTH = 200;

    private static final String[] KEY_FIELDS = {"user", "ip", "role", "action", "formId"};

    private static volatile SecurityEventLogger instance = new SecurityEventLogger();

    private static volatile LongSupplier clock = System::currentTimeMillis;

    @Value("${fh.security.event-log.enabled:true}")
    private boolean enabled = true;

    private final Map<String, KeyState> keys = new LinkedHashMap<String, KeyState>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, KeyState> eldest) {
            return size() > MAX_KEYS;
        }
    };

    private final Map<String, CodeState> codes = new HashMap<>();

    @PostConstruct
    void init() {
        instance = this;
    }

    /**
     * Logs a security event, aggregating repetitions within the window.
     *
     * @param code            stable event code, e.g. {@link #ACTION_UNAVAILABLE}
     * @param fieldValuePairs correlation fields in {@code name=value} form
     */
    public static void warn(String code, String... fieldValuePairs) {
        instance.logWarn(code, fieldValuePairs);
    }

    /* Test hooks - package private on purpose, no production caller. */

    static void setClock(LongSupplier timeSupplier) {
        clock = timeSupplier;
    }

    static void setEnabled(boolean value) {
        instance.enabled = value;
    }

    static void clearState() {
        instance.keys.clear();
        instance.codes.clear();
    }


    private synchronized void logWarn(String code, String... fieldValuePairs) {
        if (!enabled) {
            return;
        }

        Map<String, String> fields = parse(fieldValuePairs);
        long now = clock.getAsLong();

        CodeState codeState = codes.get(code);
        if (codeState == null) {
            codeState = new CodeState(now);
            codes.put(code, codeState);
        } else if (now - codeState.windowStart >= WINDOW_MS) {
            int suppressed = codeState.suppressed;
            codeState.windowStart = now;
            codeState.lines = 0;
            codeState.suppressed = 0;
            if (suppressed > 0) {
                SECURITY.warn(EVENT_FLOOD + " code=" + code + " suppressed=" + suppressed + " window=60s");
            }
        }

        String key = aggregateKey(code, fields);
        KeyState state = keys.get(key);

        if (state == null) {
            keys.put(key, new KeyState(now));
            emit(code, codeState, fields, 1);
            return;
        }

        if (now - state.windowStart >= WINDOW_MS) {
            int occurrencesInClosedWindow = state.count;
            state.windowStart = now;
            state.count = 1;
            emit(code, codeState, fields, occurrencesInClosedWindow > 1 ? occurrencesInClosedWindow : 1);
            return;
        }

        state.count++;

        if (now - state.escalationStart >= ESCALATION_WINDOW_MS) {
            state.escalationStart = now;
            state.escalationCount = 0;
            state.escalated = false;
        }
        state.escalationCount++;

        if (!state.escalated && state.escalationCount >= escalationThreshold(code)) {
            state.escalated = true;
            SECURITY.error(SUSPECTED_SCRIPTED_UI + " code=" + code
                    + " " + format(fields)
                    + " count=" + state.escalationCount + " window=300s");
            log.debug("Escalated security event {} after {} occurrences", code, state.escalationCount);
        }
    }

    private void emit(String code, CodeState codeState, Map<String, String> fields, int count) {
        if (codeState.lines >= MAX_LINES_PER_CODE) {
            codeState.suppressed++;
            return;
        }
        codeState.lines++;

        StringBuilder line = new StringBuilder(code);
        String formatted = format(fields);
        if (!formatted.isEmpty()) {
            line.append(' ').append(formatted);
        }
        if (count > 1) {
            line.append(" count=").append(count).append(" window=60s");
        }
        SECURITY.warn(line.toString());
    }

    private int escalationThreshold(String code) {
        return ACTION_UNAVAILABLE.equals(code) || AUTH_DENIED.equals(code)
                ? SCRIPTED_UI_ESCALATION_THRESHOLD
                : DEFAULT_ESCALATION_THRESHOLD;
    }

    private String aggregateKey(String code, Map<String, String> fields) {
        StringBuilder key = new StringBuilder(code);
        for (String keyField : KEY_FIELDS) {
            key.append('|').append(fields.getOrDefault(keyField, ""));
        }
        return key.toString();
    }

    private static Map<String, String> parse(String... fieldValuePairs) {
        Map<String, String> fields = new LinkedHashMap<>();
        if (fieldValuePairs == null) {
            return fields;
        }
        for (String pair : fieldValuePairs) {
            if (pair == null || pair.isEmpty()) {
                continue;
            }
            int separator = pair.indexOf('=');
            String name = separator < 0 ? pair : pair.substring(0, separator);
            String value = separator < 0 ? "" : pair.substring(separator + 1);
            fields.put(sanitize(name), sanitize(value));
        }
        return fields;
    }

    private static String format(Map<String, String> fields) {
        StringBuilder text = new StringBuilder();
        for (Map.Entry<String, String> field : fields.entrySet()) {
            if (text.length() > 0) {
                text.append(' ');
            }
            text.append(field.getKey()).append('=').append(field.getValue());
        }
        return text.toString();
    }

    /**
     * Prevents log forging: control characters are replaced and values are truncated.
     */
    private static String sanitize(String value) {
        String sanitized = value.replace('\r', '_').replace('\n', '_');
        return sanitized.length() > MAX_FIELD_VALUE_LENGTH
                ? sanitized.substring(0, MAX_FIELD_VALUE_LENGTH)
                : sanitized;
    }

    private static final class KeyState {
        private long windowStart;
        private int count;
        private long escalationStart;
        private int escalationCount;
        private boolean escalated;

        private KeyState(long windowStart) {
            this.windowStart = windowStart;
            this.escalationStart = windowStart;
            this.count = 1;
        }
    }

    private static final class CodeState {
        private long windowStart;
        private int lines;
        private int suppressed;

        private CodeState(long windowStart) {
            this.windowStart = windowStart;
        }
    }
}
