package fr.ses10doigts.tradeIO5.controller;

import fr.ses10doigts.tradeIO5.security.service.IAuthenticationFacade;
import fr.ses10doigts.tradeIO5.service.user.mcp.McpTokenService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/** Accès agents (MCP) de l'utilisateur connecté : uniquement ses propres tokens. */
@RestController
@RequestMapping("/api/user/mcp-tokens")
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
public class UserMcpTokenController {

    public record CreateRequest(String name) {
    }

    private final McpTokenService service;
    private final IAuthenticationFacade authenticationFacade;

    @GetMapping
    public List<McpTokenService.TokenView> list() {
        return service.list(authenticationFacade.getConnectedUser());
    }

    /** Seule réponse contenant le token en clair. */
    @PostMapping
    public ResponseEntity<McpTokenService.Created> create(@RequestBody CreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore())
                .body(service.create(authenticationFacade.getConnectedUser(), request.name()));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> revoke(@PathVariable Long id) {
        return service.revoke(authenticationFacade.getConnectedUser(), id)
                ? ResponseEntity.noContent().build()
                : ResponseEntity.notFound().build();
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> invalid(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
    }

    @ExceptionHandler(McpTokenService.LimitReachedException.class)
    public ResponseEntity<Map<String, String>> limit(McpTokenService.LimitReachedException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", e.getMessage()));
    }
}
