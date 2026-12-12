package fr.ses10doigts.tradeIO5.security.repository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import fr.ses10doigts.tradeIO5.security.model.User;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {
	Optional<User> findByUsername(String username);

	Boolean existsByUsername(String username);

	boolean existsByUsernameIgnoreCase(String username);

	Boolean existsByEmailIgnoreCase(String email);

	Optional<User> findByEmailIgnoreCase(String email);

	/**
	 * Candidats à l'archivage sur inactivité prolongée (Palier 3, étape 6) : utilisateurs dont la
	 * dernière connexion est antérieure au seuil, et pas déjà archivés (évite de retraiter un
	 * utilisateur déjà retiré de la mémoire active).
	 */
	List<User> findByLastLoginBeforeAndArchivedAtIsNull(Instant threshold);

	/**
	 * Variante de {@link #findByLastLoginBeforeAndArchivedAtIsNull(Instant)} qui exclut en plus un
	 * utilisateur par son username — utilisée par {@code UserArchivalService} pour ne jamais
	 * archiver le compte technique "System" (consigne de Clem, 2026-08-17), même s'il ne se
	 * connecte jamais : il est utilisé en interne pour résoudre les credentials des providers
	 * externes (cf. {@code IndicatorCredentialResolver}, {@code MacroCredentialResolver}, {@code
	 * MediaCredentialResolver}) et ne doit pas être évincé de la mémoire active.
	 */
	List<User> findByLastLoginBeforeAndArchivedAtIsNullAndUsernameNot(Instant threshold, String username);

	/**
	 * "Utilisateur actif" pour l'itération de {@code DecisionOrchestrator} (Palier 3, étape 7,
	 * décision 9) : {@code enabled=true} et pas archivé. Décision dérivée directement de l'étape 6 —
	 * itérer sur un owner déjà archivé recréerait immédiatement l'état que l'archivage vient
	 * d'évincer, contredisant sa raison d'être. Même patron de requête dérivée que
	 * {@link #findByLastLoginBeforeAndArchivedAtIsNull(Instant)}.
	 */
	List<User> findByEnabledTrueAndArchivedAtIsNull();

	/** Destinataires du flux admin (notifications des alarmes SYSTEM) : admins actifs, non archivés. */
	List<User> findDistinctByRoles_NameAndEnabledTrueAndArchivedAtIsNull(fr.ses10doigts.tradeIO5.security.model.ERole role);
}
