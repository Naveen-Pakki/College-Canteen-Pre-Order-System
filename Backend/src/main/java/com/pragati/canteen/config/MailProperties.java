package com.pragati.canteen.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Configuration properties for optional SMTP email notifications.
 * Disabled by default until SMTP environment variables are provided.
 */
@Getter
@Setter
@Configuration
@ConfigurationProperties(prefix = "canteen.mail")
public class MailProperties {

    /**
     * Master switch for outbound SMTP email delivery.
     */
    private boolean enabled = false;

    /**
     * Sender address used for university canteen transactional emails.
     */
    private String from = "noreply@pragati.edu.in";
}

