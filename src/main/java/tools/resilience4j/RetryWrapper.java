package tools.resilience4j;

import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.slf4j.MDC;
import tools.logger.MdcKeys;

import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

@Slf4j
public class RetryWrapper {

    /// with retry use case, config can be at LOCAL level
    private static @NonNull Retry getRetry(int maxAttempts, long waitDuration) {
        // retry setup
        AtomicInteger currentAttempt = new AtomicInteger(1);
        String retryId = "retry-id" + UUID.randomUUID();
        RetryConfig retryConfig = RetryConfig.custom()
                .maxAttempts(maxAttempts)
                .waitDuration(Duration.ofMillis(waitDuration))
                .retryExceptions(Throwable.class)
                .build();
        Retry retry = Retry.of(retryId, retryConfig);
        retry.getEventPublisher()
                .onRetry(event -> {
                    MDC.put(MdcKeys.mdc_retry_current_attempt.name(), String.valueOf(currentAttempt.get()));
                    log.warn("error detected, going to RETRY. attempt: {}/{}", currentAttempt, maxAttempts, event.getLastThrowable());
                    currentAttempt.getAndIncrement();
                })
                .onError(event -> {
                    MDC.put(MdcKeys.mdc_retry_current_attempt.name(), String.valueOf(currentAttempt.get()));
                    log.error("error detected, going to STOP. attempt: {}/{}", currentAttempt, maxAttempts, event.getLastThrowable());
                    currentAttempt.getAndIncrement();
                })
                .onSuccess(event -> {
                    MDC.remove(MdcKeys.mdc_retry_current_attempt.name());
                });
        return retry;
    }

    public static <T> T retry(Supplier<T> supplier, int maxAttempts, long waitDuration) {
        Retry retry = getRetry(maxAttempts, waitDuration);
        return Retry.decorateSupplier(retry, supplier).get();
    }

    public static void retry(Runnable runnable, int maxAttempts, long waitDuration) {
        Retry retry = getRetry(maxAttempts, waitDuration);
        Retry.decorateRunnable(retry, runnable).run();
    }


}
