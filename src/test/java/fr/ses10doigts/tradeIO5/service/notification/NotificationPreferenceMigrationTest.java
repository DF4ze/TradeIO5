package fr.ses10doigts.tradeIO5.service.notification;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Arrays;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DisplayName("V23 : reprise des anciens réglages dans la matrice (comportement conservé)")
class NotificationPreferenceMigrationTest {

    private static final String SCRIPT = "/db/migration/V23__notification_preference_reprise.sql";

    private Connection db;

    @BeforeEach
    void setUp() throws SQLException {
        db = DriverManager.getConnection("jdbc:h2:mem:v23;MODE=MySQL", "sa", "");
        execute("CREATE TABLE users (id bigint PRIMARY KEY)");
        execute("CREATE TABLE roles (id int PRIMARY KEY, name varchar(20))");
        execute("CREATE TABLE user_roles (user_id bigint, role_id int)");
        execute("CREATE TABLE user_trading_settings (user_id bigint, alerts_disabled varchar(200), telegram_types varchar(200), "
                + "mail_types varchar(200), recap_enabled boolean, recap_mail boolean, recap_telegram boolean)");
        execute("CREATE TABLE notification_preference (id bigint AUTO_INCREMENT PRIMARY KEY, user_id bigint, event_code varchar(40), "
                + "channel varchar(10), enabled boolean)");
        execute("CREATE TABLE notification (id bigint PRIMARY KEY, type varchar(24), dedup_key varchar(200), cleared_at timestamp, "
                + "message varchar(500))");
        execute("INSERT INTO roles VALUES (1, 'ROLE_ADMIN')");
        // 1 : jamais réglé ; 2 : tout vidé ou coupé ; 3 : admin au mail restreint
        execute("INSERT INTO users VALUES (1), (2), (3)");
        execute("INSERT INTO user_trading_settings VALUES (2, 'BUY_BLOCKED,PLAN_PROBLEM', '', 'DATA_UNAVAILABLE', FALSE, NULL, NULL)");
        execute("INSERT INTO user_trading_settings VALUES (3, NULL, 'TRANSIT_STOCK', 'ASSET_TO_VALIDATE', NULL, FALSE, TRUE)");
        execute("INSERT INTO user_roles VALUES (3, 1)");
        execute("INSERT INTO notification VALUES (1, 'PLAN_PROBLEM', 'PLAN_PROBLEM:2026-12-01', NULL, 'Dernier plan d''ordres PARTIAL'), "
                + "(2, 'PLAN_PROBLEM', 'PLAN_PROBLEM:2026-12-02', NULL, 'Dernier plan d''ordres FAILED')");
        migrate();
    }

    @AfterEach
    void tearDown() throws SQLException {
        execute("DROP ALL OBJECTS");
        db.close();
    }

    private void execute(String sql) throws SQLException {
        try (Statement statement = db.createStatement()) {
            statement.execute(sql);
        }
    }

    private void migrate() throws SQLException {
        try (InputStream in = Objects.requireNonNull(getClass().getResourceAsStream(SCRIPT))) {
            String sql = String.join("\n", new String(in.readAllBytes(), StandardCharsets.UTF_8).lines()
                    .filter(l -> !l.startsWith("--")).toList());
            for (String statement : Arrays.stream(sql.split(";")).map(String::trim).filter(s -> !s.isEmpty()).toList()) {
                execute(statement);
            }
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    /** Canaux cochés d'un événement pour un user, triés. */
    private Set<String> channels(int user, String event) throws SQLException {
        Set<String> out = new TreeSet<>();
        try (Statement statement = db.createStatement(); ResultSet rs = statement.executeQuery(
                "SELECT channel FROM notification_preference WHERE enabled = TRUE AND user_id = " + user + " AND event_code = '" + event + "'")) {
            while (rs.next()) {
                out.add(rs.getString(1).trim());
            }
        }
        return out;
    }

    private String value(String sql) throws SQLException {
        try (Statement statement = db.createStatement(); ResultSet rs = statement.executeQuery(sql)) {
            rs.next();
            return rs.getString(1);
        }
    }

    @Test
    @DisplayName("jamais réglé : clé et plan sur Telegram et mail, le reste dans l'app ; nouveautés app et récap")
    void neverSet() throws SQLException {
        assertEquals(Set.of("MAIL", "ON_APP", "RECAP", "TELEGRAM"), channels(1, "CREDENTIAL_PROBLEM"));
        assertEquals(Set.of("MAIL", "ON_APP", "RECAP", "TELEGRAM"), channels(1, "PLAN_INCOMPLETE"));
        assertEquals(Set.of("ON_APP", "RECAP"), channels(1, "BUY_BLOCKED"));
        assertEquals(Set.of("ON_APP", "RECAP"), channels(1, "REGIME_SWITCH"));
        assertEquals(Set.of("RECAP"), channels(1, "ORDERS_EXECUTED"));
        assertEquals(Set.of("MAIL", "ON_APP", "TELEGRAM"), channels(1, "DAILY_RECAP"));
        assertEquals(Set.of(), channels(1, "SYSTEM_CRIT"));
    }

    @Test
    @DisplayName("listes vides, types coupés, récap désactivé : conservés ; seul le critique revient dans l'app")
    void disabledAndEmpty() throws SQLException {
        assertEquals(Set.of(), channels(2, "BUY_BLOCKED"));
        assertEquals(Set.of("ON_APP"), channels(2, "PLAN_PROBLEM"));
        assertEquals(Set.of(), channels(2, "PLAN_INCOMPLETE"));
        assertEquals(Set.of("MAIL", "ON_APP", "RECAP"), channels(2, "DATA_UNAVAILABLE"));
        assertEquals(Set.of("ON_APP", "RECAP"), channels(2, "CREDENTIAL_PROBLEM"));
        assertEquals(Set.of(), channels(2, "DAILY_RECAP"));
    }

    @Test
    @DisplayName("admin : alarme CRIT et actif à valider selon l'ancienne liste mail, avertissements dans l'app seule")
    void admin() throws SQLException {
        assertEquals(Set.of("ON_APP", "TELEGRAM"), channels(3, "SYSTEM_CRIT"));
        assertEquals(Set.of("ON_APP"), channels(3, "SYSTEM_WARN"));
        assertEquals(Set.of("MAIL", "ON_APP", "TELEGRAM"), channels(3, "ASSET_TO_VALIDATE"));
        assertEquals(Set.of("ON_APP", "RECAP", "TELEGRAM"), channels(3, "TRANSIT_STOCK"));
        assertEquals(Set.of("ON_APP", "TELEGRAM"), channels(3, "DAILY_RECAP"));
    }

    @Test
    @DisplayName("alerte ouverte d'un plan partiel retypée ; rejouable sans doublon")
    void retypeAndReplay() throws SQLException {
        assertEquals("PLAN_INCOMPLETE:2026-12-01", value("SELECT dedup_key FROM notification WHERE id = 1"));
        assertEquals("PLAN_PROBLEM", value("SELECT type FROM notification WHERE id = 2"));
        String count = value("SELECT COUNT(*) FROM notification_preference");
        migrate();
        assertEquals(count, value("SELECT COUNT(*) FROM notification_preference"));
    }
}
