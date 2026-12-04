package com.simon.agentcraft.security;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.net.InetAddress;
import java.net.URI;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SafeUrlValidatorTest {

    private static SafeUrlValidator.Resolver fixed(String ip) {
        return host -> new InetAddress[]{InetAddress.getByName(ip)};
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "http://127.0.0.1/",
            "http://10.1.2.3/admin",
            "http://172.16.0.1/",
            "http://192.168.1.1/",
            "http://169.254.169.254/latest/meta-data/",
            "http://100.64.0.1/",
            "http://0.0.0.0:8080/",
            "http://[::1]/",
            "http://[fd00::1]/",
            "http://[::ffff:127.0.0.1]/",
            "http://localhost:8080/actuator",
            "http://metadata.google.internal/"
    })
    void rejectsInternalTargets(String url) {
        assertThrows(SafeUrlValidator.UnsafeUrlException.class, () -> SafeUrlValidator.validate(url));
    }

    @ParameterizedTest
    @ValueSource(strings = {"file:///etc/passwd", "gopher://example.com/", "ftp://example.com/", "javascript:alert(1)"})
    void rejectsNonHttpSchemes(String url) {
        assertThrows(SafeUrlValidator.UnsafeUrlException.class, () -> SafeUrlValidator.validate(url));
    }

    @Test
    void rejectsUserInfo() {
        assertThrows(SafeUrlValidator.UnsafeUrlException.class,
                () -> SafeUrlValidator.validate("http://user:pass@93.184.216.34/"));
    }

    @Test
    void rejectsHostnameResolvingToPrivateAddress() {
        assertThrows(SafeUrlValidator.UnsafeUrlException.class,
                () -> SafeUrlValidator.validate("https://rebind.attacker.test/", fixed("10.0.0.5")));
    }

    @Test
    void acceptsPublicAddress() {
        URI uri = SafeUrlValidator.validate("https://blog.example.test/post?id=1", fixed("93.184.216.34"));
        assertEquals("blog.example.test", uri.getHost());
    }

    @Test
    void redirectIsRevalidated() {
        URI current = URI.create("http://93.184.216.34/start");
        assertThrows(SafeUrlValidator.UnsafeUrlException.class,
                () -> SafeUrlValidator.validateRedirect(current, "http://127.0.0.1/secret"));
        assertEquals("/next", SafeUrlValidator.validateRedirect(current, "/next").getPath());
    }
}
