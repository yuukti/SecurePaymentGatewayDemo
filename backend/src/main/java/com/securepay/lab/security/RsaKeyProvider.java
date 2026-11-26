package com.securepay.lab.security;

import com.securepay.lab.config.SecurePayProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

/**
 * Loads RS256 asymmetric keys from configured PEM files (production) or generates
 * an ephemeral 2048-bit RSA keypair at runtime (local dev/test). Never uses hardcoded secrets.
 */
@Component
public class RsaKeyProvider {
    private static final Logger log = LoggerFactory.getLogger(RsaKeyProvider.class);

    private final RSAPrivateKey privateKey;
    private final RSAPublicKey publicKey;

    public RsaKeyProvider(SecurePayProperties properties) {
        String privPath = properties.jwt().privateKeyPath();
        String pubPath = properties.jwt().publicKeyPath();
        if (privPath != null && !privPath.isBlank() && pubPath != null && !pubPath.isBlank()) {
            try {
                this.privateKey = loadPrivateKey(Path.of(privPath));
                this.publicKey = loadPublicKey(Path.of(pubPath));
                log.info("Loaded external RSA keypair for RS256 JWT signing from configured PEM files.");
                return;
            } catch (Exception ex) {
                throw new IllegalStateException("Failed to load configured RSA PEM keys", ex);
            }
        }
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            KeyPair kp = generator.generateKeyPair();
            this.privateKey = (RSAPrivateKey) kp.getPrivate();
            this.publicKey = (RSAPublicKey) kp.getPublic();
            log.info("Generated ephemeral 2048-bit RSA keypair for RS256 JWT signing (dev/test mode).");
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to generate RSA keypair", ex);
        }
    }

    public RSAPrivateKey getPrivateKey() {
        return privateKey;
    }

    public RSAPublicKey getPublicKey() {
        return publicKey;
    }

    private RSAPrivateKey loadPrivateKey(Path path) throws Exception {
        String pem = Files.readString(path)
                .replace("-----BEGIN PRIVATE KEY-----", "")
                .replace("-----END PRIVATE KEY-----", "")
                .replaceAll("\\s", "");
        byte[] decoded = Base64.getDecoder().decode(pem);
        return (RSAPrivateKey) KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(decoded));
    }

    private RSAPublicKey loadPublicKey(Path path) throws Exception {
        String pem = Files.readString(path)
                .replace("-----BEGIN PUBLIC KEY-----", "")
                .replace("-----END PUBLIC KEY-----", "")
                .replaceAll("\\s", "");
        byte[] decoded = Base64.getDecoder().decode(pem);
        return (RSAPublicKey) KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(decoded));
    }
}
