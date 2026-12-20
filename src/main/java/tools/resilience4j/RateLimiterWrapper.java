package tools.resilience4j;

import io.github.resilience4j.ratelimiter.RateLimiter;
import io.github.resilience4j.ratelimiter.RateLimiterConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.UUID;

/// resilience4j vs. bucket4j :
/// * resilience4j : streaming/batch with control on input flow
/// * bucket4j : API with uncontrolled input flow + distributed ratelimit stats for each executor
public class RateLimiterWrapper {

    private static final Logger log = LoggerFactory.getLogger(RateLimiterWrapper.class);

    /// with rate limiter use case, config must be at GLOBAL level \
    /// need to be used with RateLimiter.<decorator>
    public static RateLimiter getRateLimiter(int limitForPeriod,
                                             Duration timeoutDuration,
                                             Duration limitRefreshPeriod) {
        // setup
        String rateLimiterId = UUID.randomUUID().toString();
        RateLimiterConfig rateLimiterConfig = RateLimiterConfig.custom()
                .limitForPeriod(limitForPeriod)
                .limitRefreshPeriod(limitRefreshPeriod)
                .timeoutDuration(timeoutDuration)
                .build();
        RateLimiter rateLimiter = RateLimiter.of(rateLimiterId, rateLimiterConfig);
        rateLimiter.getEventPublisher()
                .onFailure(event -> {
                    log.error("rate limit reached, wait for retry");
                })
                .onSuccess(event -> {
                    log.trace("rate limit free, execution OK");
                });
        return rateLimiter;
    }

}
