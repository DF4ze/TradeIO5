package fr.ses10doigts.tradeIO5.controller;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.validation.BindException;
import org.springframework.validation.ObjectError;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.ModelAndView;

import fr.ses10doigts.tradeIO5.model.dto.tree.scenario.ScenarioOwner;
import fr.ses10doigts.tradeIO5.security.jwt.JwtUtils;
import fr.ses10doigts.tradeIO5.security.model.Role;
import fr.ses10doigts.tradeIO5.security.model.User;
import fr.ses10doigts.tradeIO5.security.model.payload.request.LoginRequest;
import fr.ses10doigts.tradeIO5.security.model.payload.request.SignupRequest;
import fr.ses10doigts.tradeIO5.security.repository.RoleRepository;
import fr.ses10doigts.tradeIO5.security.repository.UserRepository;
import fr.ses10doigts.tradeIO5.security.service.impl.UserDetailsImpl;
import fr.ses10doigts.tradeIO5.service.tree.decision.DecisionScenarioRestoreService;
import fr.ses10doigts.tradeIO5.service.user.email.EmailPolicy;
import fr.ses10doigts.tradeIO5.service.user.email.EmailVerificationService;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import fr.ses10doigts.tradeIO5.security.ratelimit.LoginAttemptService;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;

@RestController
@RequestMapping("/api/auth")
@Slf4j
public class AuthController {
    @Autowired
    AuthenticationManager authenticationManager;

    @Autowired(required = false)
    LoginAttemptService loginAttempts;

    @Autowired
    UserRepository		userRepository;

    @Autowired
    RoleRepository		roleRepository;

    @Autowired
    PasswordEncoder		encoder;

    @Autowired
    JwtUtils jwtUtils;

    /** Inscription publique ({@code tradeio.signup.enabled}) : fermée par défaut, les comptes sont créés par l'admin. */
    @org.springframework.beans.factory.annotation.Value("${tradeio.signup.enabled:false}")
    boolean signupEnabled;

    @Autowired
    DecisionScenarioRestoreService restoreService;

    @Autowired
    EmailPolicy emailPolicy;

    @Autowired
    EmailVerificationService emailVerification;


//    @GetMapping("/registerRoles")
//    public String allAccess() {
//
//	Long nb = roleRepository.count();
//	if (nb < 3) {
//	    Role u = new Role(ERole.ROLE_USER);
//	    Role m = new Role(ERole.ROLE_MODERATOR);
//	    Role a = new Role(ERole.ROLE_ADMIN);
//
//	    roleRepository.save(u);
//	    roleRepository.save(m);
//	    roleRepository.save(a);
//
//	    return "Done.";
//	}else {
//	    return "Allready Done.";
//	}
//    }

    // sert à quelque chose?
    //    @PostMapping("/signin")
    //    public ResponseEntity<?> authenticateUser(@Valid @RequestBody LoginRequest loginRequest) {
    //
    //	Authentication authentication = authenticationManager
    //		.authenticate(new UsernamePasswordAuthenticationToken(loginRequest.getUserName(), loginRequest.getPassword()));
    //
    //	SecurityContextHolder.getContext().setAuthentication(authentication);
    //
    //	UserDetailsImpl userDetails = (UserDetailsImpl) authentication.getPrincipal();
    //
    //	ResponseCookie jwtCookie = jwtUtils.generateJwtResponseCookie(userDetails);
    //
    //	List<String> roles = userDetails.getAuthorities().stream()
    //		.map(item -> item.getAuthority())
    //		.collect(Collectors.toList());
    //
    //	return ResponseEntity.ok().header(HttpHeaders.SET_COOKIE, jwtCookie.toString())
    //		.body(new UserInfoResponse(userDetails.getId(),
    //			userDetails.getUsername(),
    //			userDetails.getEmail(),
    //			roles));
    //
    //	// il serait bien de tester avec un modelAndView :
    //
    //	// ajouter dans les parametres : HttpServletResponse response
    //	// response.addCookie(new Cookie("COOKIENAME", "The cookie's value"));
    //	// Mais quelle valeur mettre dans "COOKIENAME"?
    //	// puis:
    //	//	ModelAndView mav = new ModelAndView();
    //	//	mav.addObject("loggued", true);
    //	//	mav.addObject("username", loginRequest.getUserName());
    //	//	mav.setViewName("/home");
    //	//	return mav;
    //
    //    }

    private static String clientIp() {
	if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes a) {
	    return a.getRequest().getRemoteAddr();
	}
	return "unknown";
    }

    @PostMapping("/signinForm")
    public ModelAndView authenticateUserForm(
	    @Valid @ModelAttribute LoginRequest loginRequest, HttpServletResponse response
	    ) {

	String clientIp = clientIp();
	if (loginAttempts != null && loginAttempts.isBlocked(loginRequest.getUserName(), clientIp)) {
	    log.warn("SECURITY_AUDIT login refusé (verrouillé) : compte='{}' ip={}", loginRequest.getUserName(), clientIp);
	    ModelAndView blocked = new ModelAndView("redirect:/login");
	    blocked.addObject("error", true);
	    return blocked;
	}

	try {
	    Authentication authentication = authenticationManager.authenticate(
		    new UsernamePasswordAuthenticationToken(loginRequest.getUserName(), loginRequest.getPassword()));

	    SecurityContextHolder.getContext().setAuthentication(authentication);

	    UserDetailsImpl userDetails = (UserDetailsImpl) authentication.getPrincipal();

	    userRepository.findById(userDetails.getId()).ifPresent(u -> {
		u.setLastLogin(Instant.now());

		if (u.getArchivedAt() != null) {
		    restoreService.restoreOwner(ScenarioOwner.of(u));
		    u.setArchivedAt(null);
		    log.info("User '" + u.getUsername() + "' restauré depuis l'archive à la reconnexion");
		}

		userRepository.save(u);
	    });

	    Cookie jwtCookie = jwtUtils.generateJwtCookie(userDetails);

	    response.addCookie(jwtCookie);

	    if (loginAttempts != null) {
		loginAttempts.recordSuccess(loginRequest.getUserName());
	    }
	    log.info("SECURITY_AUDIT login OK : compte='{}' ip={}", loginRequest.getUserName(), clientIp);

	} catch (RuntimeException e) {
	    if (loginAttempts != null) {
		loginAttempts.recordFailure(loginRequest.getUserName(), clientIp);
	    }
	    log.warn("SECURITY_AUDIT login KO : compte='{}' ip={} ({})", loginRequest.getUserName(), clientIp,
		    e.getClass().getSimpleName());

	    ModelAndView mav = new ModelAndView("redirect:/login");
	    mav.addObject("error", true);
	    return mav;
	}

	return new ModelAndView("redirect:/");
    }

    //    @PostMapping("/signup")
    //    public ResponseEntity<?> registerUser(@Valid @RequestBody SignupRequest signUpRequest) {
    //	logger.info("Entering SIGNUP");
    //	if (userRepository.existsByUsername(signUpRequest.getUsername())) {
    //	    logger.info("Bad request : Username is already taken!");
    //	    return ResponseEntity.badRequest().body(new MessageResponse("Error: Username is already taken!"));
    //	}
    //
    //	if (userRepository.existsByEmail(signUpRequest.getEmail())) {
    //	    logger.info("Bad request : Email is already in use!");
    //	    return ResponseEntity.badRequest().body(new MessageResponse("Error: Email is already in use!"));
    //	}
    //
    //
    //	// Create new user's account
    //	User user = new User(signUpRequest.getUsername(),
    //		signUpRequest.getEmail(),
    //		encoder.encode(signUpRequest.getPassword()));
    //
    //	List<String> strRoles = signUpRequest.getRole();
    //	Set<Role> roles = new HashSet<>();
    //
    //
    //
    //	if (strRoles == null) {
    //	    Role userRole = roleRepository.findByName(ERole.ROLE_USER).orElseThrow();
    //	    roles.add(userRole);
    //	} else {
    //
    //	    for (String role : strRoles) {
    //		ERole eRole = null;
    //		switch (role) {
    //		case "admin":
    //		    eRole = ERole.ROLE_ADMIN;
    //		    //		    Role adminRole = roleRepository.findByName(ERole.ROLE_ADMIN)
    //		    //		    .orElseThrow(
    //		    //			    () -> new RuntimeException("Error: Role " + ERole.ROLE_ADMIN + " is not found in DB."));
    //		    //		    roles.add(adminRole);
    //
    //		    break;
    //		case "mod":
    //		    eRole = ERole.ROLE_MODERATOR;
    //		    //		    Role modRole = roleRepository.findByName(ERole.ROLE_MODERATOR)
    //		    //		    .orElseThrow(
    //		    //			    () -> new RuntimeException(
    //		    //				    "Error: Role " + ERole.ROLE_MODERATOR + " is not found in DB."));
    //		    //
    //		    //		    roles.add(modRole);
    //
    //		    break;
    //		default:
    //		    eRole = ERole.ROLE_USER;
    //		    //		    Role userRole = roleRepository.findByName(ERole.ROLE_USER)
    //		    //			    .orElseThrow(
    //		    //				    () -> new RuntimeException("Error: Role " + ERole.ROLE_USER + " is not found in DB."));
    //		    //		    roles.add(userRole);
    //		}
    //
    //		Role userRole = roleRepository.findByName(eRole).orElseThrow();
    //		//			.orElseThrow(
    //		//			() -> new RuntimeException("Error: Role " + eRole + " is not found in DB."));
    //		roles.add(userRole);
    //	    }
    //	}
    //
    //	user.setRoles(roles);
    //	userRepository.save(user);
    //
    //	logger.info("User : " + user);
    //
    //	return ResponseEntity.ok(new MessageResponse("User registered successfully!"));
    //    }

    @PostMapping("/signupForm")
    public ModelAndView registerUserForm(@Valid @ModelAttribute SignupRequest signUpRequest) {
	if (!signupEnabled) {
	    log.warn("SIGNUP refusé : inscription publique fermée (tradeio.signup.enabled=false)");
	    return new ModelAndView("redirect:/login");
	}
	log.info("Entering SIGNUP");

	ModelAndView mav = new ModelAndView("redirect:/register");
	// mav.setViewName();
	String email;
	try {
	    email = emailPolicy.require(signUpRequest.getEmail());
	} catch (IllegalArgumentException e) {
	    mav.addObject("exception", e.getMessage());
	    mav.addObject("signUpRequest", signUpRequest);
	    return mav;
	}

	// Message unique : la page publique ne dit pas lequel des deux existe déjà.
	if (userRepository.existsByUsername(signUpRequest.getUsername()) || userRepository.existsByEmailIgnoreCase(email)) {
	    log.info("Bad request : identifiant ou e-mail déjà utilisé");

	    mav.addObject("exception", "Identifiant ou e-mail indisponible");
	    mav.addObject("signUpRequest", signUpRequest);
	    return mav;
	}

	// Create new user's account
	// Inscription publique : toujours ROLE_USER, les rôles éventuellement postés sont ignorés.
	Set<Role> roles = new java.util.HashSet<>();
	roleRepository.findByName(fr.ses10doigts.tradeIO5.security.model.ERole.ROLE_USER).ifPresent(roles::add);
	User user = User.builder().username(signUpRequest.getUsername()).email(email)
		.password(encoder.encode(signUpRequest.getPassword())).roles(roles).enabled(true).build();

	userRepository.save(user);

	log.info("User created : {}", user.getUsername());
	emailVerification.sendLink(user);

	mav.addObject("ok", true);
	mav.addObject("signUpRequest", signUpRequest);
	return mav;
    }

    // Sert à quelque chose?
    //    @PostMapping("/signout")
    //    public ResponseEntity<?> logoutUser() {
    //	ResponseCookie cookie = jwtUtils.getCleanJwtResponseCookie();
    //	return ResponseEntity.ok().header(HttpHeaders.SET_COOKIE, cookie.toString())
    //		.body(new MessageResponse("You've been signed out!"));
    //    }

    @GetMapping("/signoutForm")
    public ModelAndView logoutUserForm(HttpServletResponse response) {
	// Révocation réelle : les JWT émis avant cet instant sont refusés (colonne sessions_valid_after)
	if (SecurityContextHolder.getContext().getAuthentication() != null
		&& SecurityContextHolder.getContext().getAuthentication().getPrincipal() instanceof UserDetailsImpl ud) {
	    userRepository.findById(ud.getId()).ifPresent(u -> {
		u.setSessionsValidAfter(Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS));
		userRepository.save(u);
	    });
	    log.info("SECURITY_AUDIT logout : compte='{}' (sessions révoquées)", ud.getUsername());
	}
	response.addCookie(jwtUtils.getCleanJwtCookie());

	// mav.addObject("loggued", false);
	return new ModelAndView("redirect:/");

	//	ResponseCookie cookie = jwtUtils.getCleanJwtCookie();
	//	return ResponseEntity.ok().header(HttpHeaders.SET_COOKIE, cookie.toString())
	//		.body(new MessageResponse("You've been signed out!"));
    }




    @ExceptionHandler(BindException.class)
    public ModelAndView handleBindError(HttpServletRequest req, BindException ex) {
	log.info("Request: " + req.getRequestURL() + " raised BindException: " + ex);

	Map<String, String> errors = new HashMap<>();
	List<ObjectError> allErrors = ex.getBindingResult().getAllErrors();
	int i = 1;
	for (ObjectError objectError : allErrors) {
	    errors.put(objectError.getObjectName() + i++, objectError.getDefaultMessage());

	}

	ModelAndView mav;
	String requestURL = req.getRequestURL().toString();
	if (requestURL.contains("signupForm")) {
	    mav = new ModelAndView("redirect:/register");
	    mav.addAllObjects(errors);

	} else if (requestURL.contains("signinForm")) {
	    mav = new ModelAndView("redirect:/login");
	    mav.addObject("error", true);

	} else {
	    throw new RuntimeException("Unknown URL on BindException : " + requestURL);
	}

	return mav;
    }
}
