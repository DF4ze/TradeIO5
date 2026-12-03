package fr.ses10doigts.tradeIO5;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import lombok.extern.slf4j.Slf4j;

@Component
@Slf4j
public class ProfileChecker implements ApplicationRunner {


    @Autowired
    private Environment env;

    @Override
    public void run(ApplicationArguments args) {
        String[] activeProfiles = env.getActiveProfiles();
        if (activeProfiles.length == 0) {
			log.error("❌ Aucun profil Spring actif. Veuillez définir -Dspring.profiles.active=dev, prod, test...");
            System.exit(1);
        } else {
            log.info("✅ Profil actif : {}", String.join(", ", activeProfiles));
        }
    }
}