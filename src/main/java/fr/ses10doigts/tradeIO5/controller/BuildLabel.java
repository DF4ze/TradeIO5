package fr.ses10doigts.tradeIO5.controller;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Properties;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import lombok.extern.slf4j.Slf4j;

/**
 * Libellé « v5.1.1 · be9a5ba5 · 23/12 18:40 » (date du commit, heure de Paris ; {@code *} = code non commité).
 * Jar : {@code git.properties} écrit par Maven. Classes éclatées (IDE, tests) : git interrogé au démarrage,
 * le fichier de {@code target/} pouvant être périmé.
 */
@Slf4j
final class BuildLabel {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM HH:mm");
    private static final Pattern POM_VERSION =
            Pattern.compile("<artifactId>TradeIO5</artifactId>\\s*<version>([^<]+)</version>");

    private BuildLabel() {
    }

    static String read() {
        URL self = BuildLabel.class.getResource("BuildLabel.class");
        boolean exploded = self != null && "file".equals(self.getProtocol());
        String label = exploded && Files.exists(Path.of(".git")) ? fromGit() : fromJar();
        log.info("Version en service : {}", label.isEmpty() ? "inconnue" : label);
        return label;
    }

    static String format(String version, String hash, boolean dirty, String commitTime) {
        if (hash == null || hash.isBlank() || commitTime == null) {
            return "";
        }
        try {
            String date = DATE.format(OffsetDateTime.parse(commitTime).atZoneSameInstant(ZoneId.of("Europe/Paris")));
            String prefix = version == null || version.isBlank() ? "" : "v" + version + " · ";
            return prefix + hash + (dirty ? "*" : "") + " · " + date;
        } catch (DateTimeParseException e) {
            log.debug("Date de commit illisible : {}", commitTime);
            return "";
        }
    }

    private static String fromJar() {
        try (InputStream in = BuildLabel.class.getResourceAsStream("/git.properties")) {
            if (in == null) {
                return "";
            }
            Properties props = new Properties();
            props.load(in);
            return format(props.getProperty("git.build.version"), props.getProperty("git.commit.id.abbrev"),
                    Boolean.parseBoolean(props.getProperty("git.dirty")), props.getProperty("git.commit.time"));
        } catch (IOException e) {
            log.debug("git.properties illisible", e);
            return "";
        }
    }

    private static String fromGit() {
        try {
            String[] commit = git("log", "-1", "--abbrev=7", "--format=%h|%cI").split("\\|");
            if (commit.length != 2) {
                return "";
            }
            boolean dirty = !git("status", "--porcelain").isEmpty();
            Matcher version = POM_VERSION.matcher(Files.readString(Path.of("pom.xml")));
            return format(version.find() ? version.group(1) : null, commit[0], dirty, commit[1]);
        } catch (IOException e) {
            log.debug("git indisponible", e);
            return "";
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "";
        }
    }

    private static String git(String... args) throws IOException, InterruptedException {
        String[] command = new String[args.length + 1];
        command[0] = "git";
        System.arraycopy(args, 0, command, 1, args.length);
        Process process = new ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.DISCARD).start();
        String out = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
        return process.waitFor(10, TimeUnit.SECONDS) && process.exitValue() == 0 ? out : "";
    }
}
