package fr.ses10doigts.tradeIO5.service.logging;

import org.slf4j.MDC;

/**
 * Clés MDC ajoutées à chaque ligne de log (cf. {@code logback-spring.xml}). Portée = thread courant :
 * à utiliser en try-with-resources, la valeur précédente est restaurée à la fermeture.
 */
public final class LogContext implements AutoCloseable {

    public static final String RUN = "run";
    public static final String USER = "user";
    public static final String PLAN = "plan";

    private final String key;
    private final String previous;

    private LogContext(String key, Object value) {
        this.key = key;
        this.previous = MDC.get(key);
        set(key, value == null ? null : value.toString());
    }

    public static LogContext with(String key, Object value) {
        return new LogContext(key, value);
    }

    @Override
    public void close() {
        set(key, previous);
    }

    private static void set(String key, String value) {
        if (value == null) {
            MDC.remove(key);
        } else {
            MDC.put(key, value);
        }
    }
}
