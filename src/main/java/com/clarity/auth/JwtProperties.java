package com.clarity.auth;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * JWT configuration from application.yml.
 *
 * <pre>
 * clarity:
 *   jwt:
 *     secret: &lt;base64-encoded 256-bit key&gt;
 *     expiry-secs: 604800  # 7 days
 * </pre>
 */
@Component
@ConfigurationProperties(prefix = "clarity.jwt")
public class JwtProperties {

    /** HS256 signing secret — 256-bit base64-encoded string. */
    private String secret = "Y2xhcml0eS1qd3Qtc2VjcmV0LWtleS1mb3ItZGV2ZWxvcG1lbnQtb25seS0h";

    /** Token validity in seconds. Default = 7 days. */
    private long expirySecs = 604_800L;

    public String getSecret() {
        return secret;
    }

    public void setSecret(String secret) {
        this.secret = secret;
    }

    public long getExpirySecs() {
        return expirySecs;
    }

    public void setExpirySecs(long expirySecs) {
        this.expirySecs = expirySecs;
    }
}
