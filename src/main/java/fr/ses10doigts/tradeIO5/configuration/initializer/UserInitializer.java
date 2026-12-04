package fr.ses10doigts.tradeIO5.configuration.initializer;

import fr.ses10doigts.tradeIO5.security.model.ERole;
import fr.ses10doigts.tradeIO5.security.model.Role;
import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.security.repository.RoleRepository;
import fr.ses10doigts.tradeIO5.security.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.*;
import lombok.extern.slf4j.Slf4j;

@Component
@RequiredArgsConstructor
@Order(20)
@Slf4j
public class UserInitializer implements CommandLineRunner {


	private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
	private final Environment environment;

    @Override
    public void run(String... args) {
        Optional<User> existing = userRepository.findByUsername("OKlm");

        if (existing.isEmpty()) {
            Set<Role> roles = new HashSet<>();
            for (ERole roleName : ERole.values()) {
                if (roleName != ERole.ROLE_SYS) {
                    roleRepository.findByName(roleName).ifPresent(roles::add);
                }
            }

            User user = User.builder()
                .username("OKlm")
                .email("oklm@example.com")
                .password(passwordEncoder.encode("V!veLaV!e31!"))
                .roles(roles)
                .enabled(true)
                .build();

            userRepository.save(user);

			log.info("✅ Utilisateur OKlm créé (tous les rôles sauf ROLE_SYS).");
        }

        existing = userRepository.findByUsername("System");

        if (existing.isEmpty()) {
            Set<Role> roles = new HashSet<>();
            roleRepository.findByName(ERole.ROLE_SYS).ifPresent(roles::add);

            User user = User.builder()
                    .username("System")
                    .email("system@example.com")
                    .password(passwordEncoder.encode("jkmq'è_çsjkd'(-nfqmng154é'(-(è'))"))
                    .roles(roles)
                    .enabled(true)
                    .build();

            userRepository.save(user);

            log.info("✅ Utilisateur System créé.");
        }else{
            log.debug("✅ Utilisateur System déjà créé.");
        }

		List<String> activeProfiles = Arrays.asList(environment.getActiveProfiles());
		if (activeProfiles.contains("dev")) {
			log.debug("🔐 Compte de test :");
			log.debug("URL       : http://localhost:8080/login");
			log.debug("Utilisateur : OKlm");
			log.debug("Mot de passe : V!veLaV!e31!");
		}
    }
}