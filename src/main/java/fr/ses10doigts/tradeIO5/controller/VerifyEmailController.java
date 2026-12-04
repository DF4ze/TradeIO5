package fr.ses10doigts.tradeIO5.controller;

import fr.ses10doigts.tradeIO5.service.user.email.EmailVerificationService;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Page publique de confirmation d'adresse. GET : bouton de confirmation (les scanners de liens ne valident rien) ; POST : consomme le lien.
 * Échec indifférencié, aucune adresse ni identité affichée.
 */
@Controller
@RequestMapping(EmailVerificationService.PATH)
@RequiredArgsConstructor
public class VerifyEmailController {

    private static final String VIEW = "verify-email";

    private final EmailVerificationService service;

    @GetMapping
    public String show(@RequestParam(name = "token", required = false) String token, Model model, HttpServletResponse response) {
        harden(response);
        boolean valid = service.isUsable(token);
        model.addAttribute("valid", valid);
        model.addAttribute("done", false);
        model.addAttribute("token", valid ? token : null);
        return VIEW;
    }

    @PostMapping
    public String confirm(@RequestParam(name = "token", required = false) String token, Model model, HttpServletResponse response) {
        harden(response);
        boolean done = service.confirm(token);
        model.addAttribute("valid", done);
        model.addAttribute("done", done);
        return VIEW;
    }

    private static void harden(HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        response.setHeader("Referrer-Policy", "no-referrer");
    }
}
