package fr.ses10doigts.tradeIO5.security.jwt;
import java.io.IOException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Component
public class AuthEntryPointJwt implements AuthenticationEntryPoint {

    private static final Logger logger = LoggerFactory.getLogger(AuthEntryPointJwt.class);


    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
	    AuthenticationException authException) throws IOException, ServletException {
	// DEBUG : session absente/expirée = cas normal (redirection /login), pas une erreur applicative
	// (sinon l'alarme Docteur LOG_ERRORS s'ouvre à chaque expiration de cookie).
	logger.debug("Unauthorized : {} : {}", authException.getMessage(), request.getServletPath());

	response.sendRedirect(request.getContextPath() + "/login");

	//	response.setContentType(MediaType.APPLICATION_JSON_VALUE);
	//	response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
	//
	//	final Map<String, Object> body = new HashMap<>();
	//	body.put("status", HttpServletResponse.SC_UNAUTHORIZED);
	//	body.put("error", "Unauthorized");
	//	body.put("message", authException.getMessage());
	//	body.put("path", request.getServletPath());
	//
	//	final ObjectMapper mapper = new ObjectMapper();
	//	mapper.writeValue(response.getOutputStream(), body);
    }

}