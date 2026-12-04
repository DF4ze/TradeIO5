package fr.ses10doigts.tradeIO5.controller;

import fr.ses10doigts.tradeIO5.service.user.password.PasswordPolicy;
import fr.ses10doigts.tradeIO5.service.user.password.PasswordResetService;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Pages publiques du mot de passe oublié : demande par adresse (réponse identique que le compte existe ou non) et saisie du nouveau mot de
 * passe depuis le lien (le GET ne consomme rien).
 */
@Controller
@RequiredArgsConstructor
public class PasswordResetController {

    public static final String FORGOT_PATH = "/forgot-password";
    private static final String FORGOT_VIEW = "forgot-password";
    private static final String RESET_VIEW = "reset-password";

    private final PasswordResetService service;

    @GetMapping(FORGOT_PATH)
    public String forgot(Model model, HttpServletResponse response) {
        harden(response);
        model.addAttribute("available", service.available());
        model.addAttribute("sent", false);
        return FORGOT_VIEW;
    }

    @PostMapping(FORGOT_PATH)
    public String request(@RequestParam(name = "email", required = false) String email, Model model, HttpServletResponse response) {
        harden(response);
        boolean available = service.available();
        if (available) {
            service.requestByEmail(email);
        }
        model.addAttribute("available", available);
        model.addAttribute("sent", available);
        return FORGOT_VIEW;
    }

    @GetMapping(PasswordResetService.PATH)
    public String show(@RequestParam(name = "token", required = false) String token, Model model, HttpServletResponse response) {
        harden(response);
        return form(model, token, service.isUsable(token), false, null);
    }

    @PostMapping(PasswordResetService.PATH)
    public String reset(@RequestParam(name = "token", required = false) String token,
                        @RequestParam(name = "password", required = false) String password,
                        @RequestParam(name = "confirmation", required = false) String confirmation,
                        Model model, HttpServletResponse response) {
        harden(response);
        try {
            boolean done = service.reset(token, password, confirmation);
            return form(model, token, done, done, null);
        } catch (IllegalArgumentException e) {
            return form(model, token, true, false, e.getMessage());
        }
    }

    private static String form(Model model, String token, boolean valid, boolean done, String error) {
        model.addAttribute("valid", valid);
        model.addAttribute("done", done);
        model.addAttribute("error", error);
        model.addAttribute("token", valid && !done ? token : null);
        model.addAttribute("minLength", PasswordPolicy.MIN_LENGTH);
        return RESET_VIEW;
    }

    private static void harden(HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        response.setHeader("Referrer-Policy", "no-referrer");
    }
}
