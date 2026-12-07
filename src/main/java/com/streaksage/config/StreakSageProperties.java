package com.streaksage.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@Getter
@Setter
@ConfigurationProperties(prefix = "streaksage")
public class StreakSageProperties {

    private Kafka kafka = new Kafka();
    private Cache cache = new Cache();
    private Archival archival = new Archival();
    private Completion completion = new Completion();
    private Cors cors = new Cors();
    private Security security = new Security();
    private Ui ui = new Ui();
    private Mail mail = new Mail();
    private OAuth oauth = new OAuth();

    @Getter
    @Setter
    public static class Kafka {
        private Topics topics = new Topics();
        private int partitions = 3;
    }

    @Getter
    @Setter
    public static class Topics {
        private String habitEvents = "habit-events";
        private String archivalCommands = "habit-archival-commands";
    }

    @Getter
    @Setter
    public static class Cache {
        private Duration streakTtl = Duration.ofHours(6);
        private Duration statsTtl = Duration.ofHours(1);
    }

    @Getter
    @Setter
    public static class Archival {
        private boolean enabled = true;
        private String cron = "0 30 2 * * *";
        private int completionRetentionDays = 365;
        private int eventLogRetentionDays = 90;
        private int batchSize = 1000;
    }

    @Getter
    @Setter
    public static class Completion {
        /** How many days into the past a completion may be logged. */
        private int maxBackfillDays = 30;
    }

    @Getter
    @Setter
    public static class Cors {
        /** Origins allowed to call the API from a browser (the separately hosted UI). */
        private java.util.List<String> allowedOrigins = new java.util.ArrayList<>();
    }

    @Getter
    @Setter
    public static class Security {
        private Jwt jwt = new Jwt();
    }

    @Getter
    @Setter
    public static class Jwt {
        /** Base64-encoded HMAC key, at least 256 bits. */
        private String secret;
        private Duration ttl = Duration.ofHours(12);
        private String issuer = "streaksage";
    }

    @Getter
    @Setter
    public static class Ui {
        /** Where links in emails and OAuth redirects point when the request doesn't say. */
        private String baseUrl = "http://localhost:3001";
    }

    @Getter
    @Setter
    public static class Mail {
        private String from = "StreakSage <no-reply@streaksage.local>";
        private Duration otpTtl = Duration.ofMinutes(10);
        private int otpMaxAttempts = 5;
        private Duration passwordResetTtl = Duration.ofMinutes(30);
    }

    @Getter
    @Setter
    public static class OAuth {
        private Provider google = new Provider();
        private Provider github = new Provider();
        private Demo demo = new Demo();
    }

    @Getter
    @Setter
    public static class Provider {
        private String clientId;
        private String clientSecret;

        public boolean isConfigured() {
            return clientId != null && !clientId.trim().isEmpty()
                    && clientSecret != null && !clientSecret.trim().isEmpty();
        }
    }

    /** Local mock OIDC provider (navikt/mock-oauth2-server) for trying the OAuth flow without real accounts. */
    @Getter
    @Setter
    public static class Demo extends Provider {
        private boolean enabled;
        /** Issuer base as the BROWSER reaches it (authorize endpoint). */
        private String browserUrl = "http://localhost:8090/default";
        /** Issuer base as the BACKEND reaches it (token / jwks / userinfo); also the expected "iss". */
        private String serverUrl = "http://localhost:8090/default";
    }
}
