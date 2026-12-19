package fr.ses10doigts.tradeIO5.security.ratelimit;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Plafonds de débit par utilisateur sur les endpoints coûteux. */
@Configuration
public class RateLimitConfig implements WebMvcConfigurer {

    @Value("${tradeio.ratelimit.simulations-per-minute:30}")
    private int simulationsPerMinute;

    @Value("${tradeio.ratelimit.optimizer-per-minute:10}")
    private int optimizerPerMinute;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
	registry.addInterceptor(new RateLimitInterceptor("simulations", simulationsPerMinute))
		.addPathPatterns("/api/expert/simulations/**");
	registry.addInterceptor(new RateLimitInterceptor("optimizer", optimizerPerMinute))
		.addPathPatterns("/api/admin/optimizer/**");
    }
}
