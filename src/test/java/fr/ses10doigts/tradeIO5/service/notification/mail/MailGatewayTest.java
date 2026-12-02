package fr.ses10doigts.tradeIO5.service.notification.mail;

import jakarta.mail.AuthenticationFailedException;
import jakarta.mail.Address;
import jakarta.mail.SendFailedException;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("MailGateway : disponibilité, envoi, classement des échecs")
@SuppressWarnings("unchecked")
class MailGatewayTest {

    private static MailGateway gateway(JavaMailSender sender, String from, String redirect) {
        ObjectProvider<JavaMailSender> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(sender);
        return new MailGateway(provider, from, "TradeIO", "https://tradeio.example/", redirect);
    }

    @Test
    @DisplayName("disponible seulement avec un relais ET un expéditeur ; URL d'app sans « / » final")
    void availability() {
        JavaMailSender sender = new JavaMailSenderImpl();
        assertTrue(gateway(sender, "tradeio@example.org", "").available());
        assertFalse(gateway(null, "tradeio@example.org", "").available());
        assertFalse(gateway(sender, "", "").available());
        assertEquals("https://tradeio.example", gateway(sender, "a@b.c", "").appUrl());
        assertEquals("test@example.org", gateway(sender, "a@b.c", " test@example.org ").redirectTo().orElseThrow());
        assertTrue(gateway(sender, "a@b.c", "").redirectTo().isEmpty());
    }

    @Test
    @DisplayName("envoi : expéditeur, destinataire, sujet, parties texte + HTML, en-têtes de désinscription")
    void send() throws Exception {
        JavaMailSenderImpl real = spy(new JavaMailSenderImpl());
        doNothing().when(real).send(any(MimeMessage.class));
        gateway(real, "tradeio@example.org", "").send("bob@example.org", "[TradeIO] sujet", "texte", "<p>html</p>", "https://tradeio.example/unsub");
        ArgumentCaptor<MimeMessage> cap = ArgumentCaptor.forClass(MimeMessage.class);
        verify(real).send(cap.capture());
        MimeMessage m = cap.getValue();
        m.saveChanges();
        assertEquals("[TradeIO] sujet", m.getSubject());
        assertEquals("bob@example.org", ((InternetAddress) m.getRecipients(MimeMessage.RecipientType.TO)[0]).getAddress());
        assertEquals("tradeio@example.org", ((InternetAddress) m.getFrom()[0]).getAddress());
        assertEquals("<https://tradeio.example/unsub>", m.getHeader("List-Unsubscribe")[0]);
        assertEquals("List-Unsubscribe=One-Click", m.getHeader("List-Unsubscribe-Post")[0]);
    }

    @Test
    @DisplayName("échec d'authentification : AUTH ; adresse invalide : REJECTED ; reste : UNAVAILABLE")
    void classify() {
        assertEquals(MailSendErrorReason.AUTH, MailGateway.classify(new MailAuthenticationException("x")));
        MailSendException auth = new MailSendException("x", new AuthenticationFailedException("535"));
        assertEquals(MailSendErrorReason.AUTH, MailGateway.classify(auth));
        SendFailedException invalid = new SendFailedException("550", null, new Address[0], new Address[0], new Address[]{new InternetAddress()});
        assertEquals(MailSendErrorReason.REJECTED, MailGateway.classify(new MailSendException("x", invalid)));
        Map<Object, Exception> failed = new HashMap<>();
        failed.put("m", invalid);
        assertEquals(MailSendErrorReason.REJECTED, MailGateway.classify(new MailSendException(failed)));
        assertEquals(MailSendErrorReason.UNAVAILABLE, MailGateway.classify(new MailSendException("connexion refusée", new java.net.ConnectException())));
        assertTrue(MailSendErrorReason.UNAVAILABLE.isRetryable());
        assertFalse(MailSendErrorReason.AUTH.isRetryable());
        assertFalse(MailSendErrorReason.REJECTED.isRetryable());
    }

    @Test
    @DisplayName("l'exception transportée porte la cause classée, sans contenu du mail")
    void sendFailure() {
        JavaMailSenderImpl real = spy(new JavaMailSenderImpl());
        doThrow(new MailAuthenticationException("535 5.7.8 mauvais identifiants")).when(real).send(any(MimeMessage.class));
        MailTransportException e = assertThrows(MailTransportException.class,
                () -> gateway(real, "tradeio@example.org", "").send("bob@example.org", "s", "t", null, null));
        assertEquals(MailSendErrorReason.AUTH, e.getReason());
        assertEquals("AUTH", e.getMessage());
    }
}
