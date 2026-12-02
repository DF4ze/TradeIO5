package fr.ses10doigts.tradeIO5.model.entity.doctor;

/**
 * Résultat d'un contrôle du Docteur, du plus bénin au plus grave ({@code UNKNOWN} : pas de donnée pour juger, jamais d'alarme ;
 * {@code INFO} : alarme visible mais jamais comptée, ex. défaut de stratégie sur un lien en simulation).
 */
public enum DoctorStatus {
    OK, UNKNOWN, INFO, WARN, CRIT;

    /** Rang de gravité d'une alarme (INFO = 0, jamais comptée ; WARN < CRIT). */
    public int severityRank() {
        return switch (this) {
            case WARN -> 1;
            case CRIT -> 2;
            default -> 0;
        };
    }
}
