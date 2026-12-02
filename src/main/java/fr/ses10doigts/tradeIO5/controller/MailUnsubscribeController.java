package fr.ses10doigts.tradeIO5.controller;

import fr.ses10doigts.tradeIO5.service.notification.NotificationTexts;
import fr.ses10doigts.tradeIO5.service.notification.mail.MailUnsubscribeService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Désinscription par type depuis un lien de mail, sans connexion (URL signée, voir {@link MailUnsubscribeService}). GET : page de confirmation (les
 * scanners de liens ne désinscrivent personne) ; POST : effectue la désinscription (bouton de la page, ou « one-click » RFC 8058 d'un client mail).
 */
@Controller
@RequestMapping(MailUnsubscribeService.PATH)
@RequiredArgsConstructor
public class MailUnsubscribeController {

    private final MailUnsubscribeService service;

    @GetMapping
    public String confirm(@RequestParam(name = "u", required = false) Long userId, @RequestParam(name = "t", required = false) String type,
                          @RequestParam(name = "s", required = false) String signature, Model model) {
        var target = service.verify(userId, type, signature);
        model.addAttribute("valid", target.isPresent());
        model.addAttribute("done", false);
        target.ifPresent(found -> {
            model.addAttribute("label", NotificationTexts.label(found.type()));
            model.addAttribute("u", userId);
            model.addAttribute("t", type);
            model.addAttribute("s", signature);
        });
        return "mail-unsubscribe";
    }

    @PostMapping
    public String unsubscribe(@RequestParam(name = "u", required = false) Long userId, @RequestParam(name = "t", required = false) String type,
                              @RequestParam(name = "s", required = false) String signature, Model model) {
        var target = service.unsubscribe(userId, type, signature);
        model.addAttribute("valid", target.isPresent());
        model.addAttribute("done", target.isPresent());
        target.ifPresent(t -> model.addAttribute("label", NotificationTexts.label(t.type())));
        return "mail-unsubscribe";
    }
}
