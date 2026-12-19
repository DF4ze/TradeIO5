package fr.ses10doigts.tradeIO5.controller;

import fr.ses10doigts.tradeIO5.service.help.HelpPage;
import fr.ses10doigts.tradeIO5.service.help.HelpService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

/** Aide utilisateur (lecture seule) : sommaire et contenu markdown des pages publiques de {@code docs/user/}. */
@RestController
@RequestMapping("/api/help")
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
public class HelpController {

    public record Summary(String id, String titre, String groupe, int ordre, String resume) {
    }

    public record Content(String id, String titre, String groupe, int ordre, String resume, String markdown) {
    }

    private final HelpService help;

    @GetMapping
    public List<Summary> list() {
        return help.list().stream().map(p -> new Summary(p.id(), p.titre(), p.groupe(), p.ordre(), p.resume())).toList();
    }

    @GetMapping("/{id:[a-z0-9-]{1,40}}")
    public Content get(@PathVariable String id) {
        HelpPage p = help.find(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Page d'aide inconnue"));
        return new Content(p.id(), p.titre(), p.groupe(), p.ordre(), p.resume(), p.markdown());
    }
}
