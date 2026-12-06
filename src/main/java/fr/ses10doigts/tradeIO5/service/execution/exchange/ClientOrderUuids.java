package fr.ses10doigts.tradeIO5.service.execution.exchange;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.UUID;

/**
 * Identifiant client au format UUID exigé par certains exchanges (One Trading {@code client_id}, Bitvavo {@code clientOrderId}),
 * dérivé de façon déterministe du {@code clOrdId} interne : même entrée => même UUID, ce qui permet de relire et
 * d'annuler un ordre sans rien stocker. Les bits de version/variante sont forcés à v4 (RFC 4122) : One Trading refuse les autres
 * versions (« Client ID must be a v4 UUID »).
 */
final class ClientOrderUuids {

    private static final String SEED = "t5:";

    private ClientOrderUuids() {
    }

    static String of(String clOrdId) {
        byte[] b = digest((SEED + clOrdId).getBytes(StandardCharsets.UTF_8));
        b[6] = (byte) ((b[6] & 0x0f) | 0x40);
        b[8] = (byte) ((b[8] & 0x3f) | 0x80);
        ByteBuffer buf = ByteBuffer.wrap(b);
        return new UUID(buf.getLong(), buf.getLong()).toString();
    }

    private static byte[] digest(byte[] in) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(in);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 indisponible", e);
        }
    }
}
