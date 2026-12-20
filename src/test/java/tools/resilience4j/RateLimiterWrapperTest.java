package tools.resilience4j;

import io.github.resilience4j.ratelimiter.RateLimiter;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;

import java.time.Duration;

class RateLimiterWrapperTest {

    @Test
    void test_simple_rate_limiter() {
        // given
        RateLimiter rateLimiter = RateLimiterWrapper.getRateLimiter(1, Duration.ofMillis(1000), Duration.ofMillis(1000));
        Runnable r1 = () -> System.out.println("hello :)");

        // when
        long l = System.currentTimeMillis();
        RateLimiter.decorateRunnable(rateLimiter, r1).run();
        RateLimiter.decorateRunnable(rateLimiter, r1).run();

        // then
        Assertions.assertThat(System.currentTimeMillis() - l).isGreaterThanOrEqualTo(1000);
    }

}