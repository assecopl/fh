package pl.fhframework.core;

/**
 * Thrown when a client asks to start a use case that is not registered in the use case registry.
 *
 * The message is intentionally generic: a response must never expose application class or package
 * names. The attempted name is logged server side as {@code SEC_UC_NOT_ALLOWED}.
 */
public class FhUseCaseNotAllowedException extends FhException {

    public FhUseCaseNotAllowedException() {
        super("Use case not allowed");
    }
}
