package fr.ses10doigts.tradeIO5.configuration;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.thymeleaf.spring6.view.ThymeleafViewResolver;

/** Expose {@code devFrame} aux templates : liseré rouge en profil dev (cf. {@code fragments/brand :: icons}). */
@Configuration
public class DevFrameConfiguration {

    public DevFrameConfiguration(ObjectProvider<ThymeleafViewResolver> resolvers, Environment environment) {
        resolvers.forEach(r -> r.addStaticVariable("devFrame", environment.matchesProfiles("dev")));
    }
}
