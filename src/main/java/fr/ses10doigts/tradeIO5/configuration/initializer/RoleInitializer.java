package fr.ses10doigts.tradeIO5.configuration.initializer;

import java.util.Arrays;

import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import fr.ses10doigts.tradeIO5.security.model.ERole;
import fr.ses10doigts.tradeIO5.security.model.Role;
import fr.ses10doigts.tradeIO5.security.repository.RoleRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component
@RequiredArgsConstructor
@Order(10)
@Slf4j
public class RoleInitializer implements CommandLineRunner {


    private final RoleRepository roleRepository;

    @Override
    public void run(String... args) {
        Arrays.stream(ERole.values())
            .filter(roleEnum -> roleRepository.findByName(roleEnum).isEmpty())
            .forEach(roleEnum -> {
                roleRepository.save(new Role(null, roleEnum));
                log.info("✅ Rôle initialisé : {}", roleEnum);
            });
    }
}