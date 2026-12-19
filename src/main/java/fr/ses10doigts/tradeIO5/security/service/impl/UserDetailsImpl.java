package fr.ses10doigts.tradeIO5.security.service.impl;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import com.fasterxml.jackson.annotation.JsonIgnore;

import fr.ses10doigts.tradeIO5.security.model.User;


public class UserDetailsImpl implements UserDetails {
    private static final long serialVersionUID = 1L;

    private Long id;

    private String username;

    private String email;

    @JsonIgnore
    private String password;

    private Collection<? extends GrantedAuthority> authorities;

    private Instant passwordChangedAt;
    private Instant sessionsValidAfter;

    private boolean enabled = true;

    public UserDetailsImpl(Long id, String username, String email, String password,
	    Collection<? extends GrantedAuthority> authorities) {
	this.id = id;
	this.username = username;
	this.email = email;
	this.password = password;
	this.authorities = authorities;
    }

    public static UserDetailsImpl build(User user) {
	List<GrantedAuthority> authorities = user.getRoles().stream()
		.map(role -> new SimpleGrantedAuthority(role.getName().name()))
		.collect(Collectors.toList());

	UserDetailsImpl details = new UserDetailsImpl(
		user.getId(),
		user.getUsername(),
		user.getEmail(),
		user.getPassword(),
		authorities);
	details.passwordChangedAt = user.getPasswordChangedAt();
	details.sessionsValidAfter = user.getSessionsValidAfter();
	details.enabled = user.isEnabled();
	return details;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
	return authorities;
    }

    public Long getId() {
	return id;
    }

    public Instant getPasswordChangedAt() {
	return passwordChangedAt;
    }

    /** Instant avant lequel toute session est refusée : le plus récent de changement de mot de passe et de révocation. */
    public Instant getSessionsInvalidBefore() {
	if (passwordChangedAt == null) {
	    return sessionsValidAfter;
	}
	if (sessionsValidAfter == null) {
	    return passwordChangedAt;
	}
	return passwordChangedAt.isAfter(sessionsValidAfter) ? passwordChangedAt : sessionsValidAfter;
    }

    public String getEmail() {
	return email;
    }

    @Override
    public String getPassword() {
	return password;
    }

    @Override
    public String getUsername() {
	return username;
    }

    @Override
    public boolean isAccountNonExpired() {
	return true;
    }

    @Override
    public boolean isAccountNonLocked() {
	return true;
    }

    @Override
    public boolean isCredentialsNonExpired() {
	return true;
    }

    @Override
    public boolean isEnabled() {
	return enabled;
    }

    @Override
    public boolean equals(Object o) {
	if (this == o) {
	    return true;
	}
	if (o == null || getClass() != o.getClass()) {
	    return false;
	}
	UserDetailsImpl user = (UserDetailsImpl) o;
	return Objects.equals(id, user.id);
    }
}