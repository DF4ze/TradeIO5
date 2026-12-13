package fr.ses10doigts.tradeIO5.service.connector;

import org.springframework.stereotype.Component;

import java.util.Optional;

/** Issue du dernier appel LLM (en mémoire, vidée au redémarrage), lue par le Docteur. */
@Component
public class LlmCallMonitor {

    /** Échec du dernier appel ; {@code status} = code HTTP, nul si le provider n'a pas répondu. */
    public record Failure(Integer status, String message) {
    }

    private volatile Failure failure;
    private volatile boolean called;

    public void success() {
        failure = null;
        called = true;
    }

    public void failure(Integer status, String message) {
        failure = new Failure(status, message);
        called = true;
    }

    public boolean hasCalled() {
        return called;
    }

    public Optional<Failure> lastFailure() {
        return Optional.ofNullable(failure);
    }
}
