package fr.ses10doigts.tradeIO5.controller;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/** Pages publiques du pied de page : mentions légales, conditions d'utilisation, contact ({@code tradeio.legal.*}). */
@Controller
public class LegalPagesController {

    @Value("${tradeio.legal.contact-email:}")
    private String contactEmail = "";

    @Value("${tradeio.legal.host-name:}")
    private String hostName = "";

    @Value("${tradeio.legal.host-address:}")
    private String hostAddress = "";

    @Value("${tradeio.legal.host-phone:}")
    private String hostPhone = "";

    @GetMapping("/mentions-legales")
    public String legalNotice(Model model) {
        model.addAttribute("hostName", hostName);
        model.addAttribute("hostAddress", hostAddress);
        model.addAttribute("hostPhone", hostPhone);
        return "legal-notice";
    }

    @GetMapping("/conditions")
    public String terms() {
        return "terms";
    }

    @GetMapping("/contact")
    public String contact(Model model) {
        model.addAttribute("contactEmail", contactEmail);
        return "contact";
    }
}
