package pl.fhframework.core.dynamic;

import java.util.concurrent.TimeUnit;

/**
 * Readiness of the dynamic class repository. Dynamic classes are loaded when the application
 * context is refreshed, which happens after the web server starts accepting connections, so the
 * first request of a session may arrive before dynamic classes are available.
 */
public interface IDynamicClassRepositoryReadiness {

    /**
     * @return true when dynamic classes are loaded and the repository can be used
     */
    boolean isReady();

    /**
     * Waits until dynamic classes are loaded.
     *
     * @param timeout maximum time to wait
     * @param unit    unit of the timeout
     * @return true when the repository is ready, false when the timeout expired or the thread was interrupted
     */
    boolean awaitReady(long timeout, TimeUnit unit);
}
