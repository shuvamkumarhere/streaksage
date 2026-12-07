package com.streaksage.mail;

import com.streaksage.config.StreakSageProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

import javax.mail.internet.MimeMessage;

/**
 * Transactional emails. Sent asynchronously so (a) SMTP latency never reaches the API and
 * (b) "forgot password" / "send code" respond in the same time whether or not the account exists.
 * Secrets (codes, links) are deliberately NOT routed through Kafka, where they'd be retained in the log.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MailService {

    private final JavaMailSender sender;
    private final StreakSageProperties props;

    @Async
    public void sendLoginCode(String to, String username, String code, long minutes) {
        send(to, "Your StreakSage sign-in code: " + code,
                "Hi " + username + ",\n\nYour sign-in code is: " + code + "\n\nIt expires in " + minutes
                        + " minutes. If you didn't ask for it, you can ignore this email.\n\n— StreakSage",
                html(username, "Your sign-in code",
                        "<p style=\"font-size:32px;font-weight:700;letter-spacing:8px;margin:16px 0\">" + code + "</p>"
                                + "<p>It expires in " + minutes + " minutes. If you didn't ask for it, you can ignore this email.</p>"));
    }

    @Async
    public void sendPasswordReset(String to, String username, String link, long minutes) {
        String safe = HtmlUtils.htmlEscape(link);
        send(to, "Reset your StreakSage password",
                "Hi " + username + ",\n\nReset your password here (valid for " + minutes + " minutes, single use):\n"
                        + link + "\n\nIf you didn't ask for this, ignore this email – your password stays unchanged.\n\n— StreakSage",
                html(username, "Reset your password",
                        "<p><a href=\"" + safe + "\" style=\"display:inline-block;background:#0f766e;color:#fff;padding:10px 18px;"
                                + "border-radius:8px;text-decoration:none;font-weight:600\">Choose a new password</a></p>"
                                + "<p>The link is valid for " + minutes + " minutes and works once.</p>"
                                + "<p style=\"color:#667080;font-size:13px\">If you didn't ask for this, ignore this email – your password stays unchanged.</p>"));
    }

    @Async
    public void sendPasswordChanged(String to, String username) {
        send(to, "Your StreakSage password was changed",
                "Hi " + username + ",\n\nYour password was just changed and all other sessions were signed out.\n"
                        + "If this wasn't you, reset your password immediately.\n\n— StreakSage",
                html(username, "Password changed",
                        "<p>Your password was just changed and all other sessions were signed out.</p>"
                                + "<p>If this wasn't you, reset your password immediately.</p>"));
    }

    private void send(String to, String subject, String text, String html) {
        try {
            MimeMessage msg = sender.createMimeMessage();
            MimeMessageHelper h = new MimeMessageHelper(msg, true, "UTF-8");
            h.setFrom(props.getMail().getFrom());
            h.setTo(to);
            h.setSubject(subject);
            h.setText(text, html);
            sender.send(msg);
            log.info("Email '{}' sent", subject.replaceAll("\\d{6}", "******"));
        } catch (Exception e) {
            log.error("Failed to send email '{}': {}", subject.replaceAll("\\d{6}", "******"), e.getMessage());
        }
    }

    private static String html(String username, String title, String body) {
        return "<div style=\"font-family:system-ui,-apple-system,Segoe UI,Roboto,sans-serif;max-width:480px;margin:auto;color:#16191d\">"
                + "<h2 style=\"margin:0 0 4px\">🔥 StreakSage</h2><h3 style=\"margin:0 0 12px\">" + title + "</h3>"
                + "<p>Hi " + HtmlUtils.htmlEscape(username) + ",</p>" + body + "</div>";
    }
}
