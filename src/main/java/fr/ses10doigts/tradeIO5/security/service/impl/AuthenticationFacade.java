package fr.ses10doigts.tradeIO5.security.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.security.repository.UserRepository;
import fr.ses10doigts.tradeIO5.security.service.IAuthenticationFacade;

@Component
@RequiredArgsConstructor
public class AuthenticationFacade implements IAuthenticationFacade {

    private final UserRepository userRepository;

    @Override
    public Authentication getAuthentication() {
	return SecurityContextHolder.getContext().getAuthentication();
    }

    @Override
    public User getConnectedUser() {
	String sUser = getAuthentication().getName();
	User user = userRepository.findByUsername(sUser)
		.orElseThrow(() -> new RuntimeException("Error: Connected user not find in DB."));

	return user;
    }
}