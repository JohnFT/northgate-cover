package com.northgate.insurance.identity.internal.adapter.out.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.Signature;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;

public final class RsaKeyProvider {

    private final RSAPrivateKey privateKey;

    private final RSAPublicKey publicKey;

    private final String keyId;

    public RsaKeyProvider(
            ResourceLoader resourceLoader,
            String privateKeyLocation,
            String publicKeyLocation,
            String keyId) {

        this.keyId = keyId;

        try {

            this.privateKey = loadPrivateKey(
                    resourceLoader.getResource(privateKeyLocation));

            this.publicKey = loadPublicKey(
                    resourceLoader.getResource(publicKeyLocation));

            validateKeyPair();

        } catch (IOException
                | GeneralSecurityException
                | IllegalArgumentException exception) {

            throw new IllegalStateException(
                    "Unable to initialize RSA signing keys",
                    exception);
        }
    }

    private RSAPrivateKey loadPrivateKey(Resource resource)
            throws IOException, GeneralSecurityException {

        byte[] keyBytes = readPem(
                resource,
                "PRIVATE KEY");

        var keySpec = new PKCS8EncodedKeySpec(keyBytes);

        var keyFactory = KeyFactory.getInstance("RSA");

        return (RSAPrivateKey) keyFactory.generatePrivate(keySpec);
    }

    private RSAPublicKey loadPublicKey(Resource resource)
            throws IOException, GeneralSecurityException {

        byte[] keyBytes = readPem(
                resource,
                "PUBLIC KEY");

        var keySpec = new X509EncodedKeySpec(keyBytes);

        var keyFactory = KeyFactory.getInstance("RSA");

        return (RSAPublicKey) keyFactory.generatePublic(keySpec);
    }

    private byte[] readPem(
            Resource resource,
            String type) throws IOException {

        String content;

        try (var inputStream = resource.getInputStream()) {

            content = new String(
                    inputStream.readAllBytes(),
                    StandardCharsets.US_ASCII).strip();
        }

        var begin = "-----BEGIN " + type + "-----";
        var end = "-----END " + type + "-----";

        if (!content.startsWith(begin)
                || !content.endsWith(end)) {

            throw new IllegalArgumentException(
                    "Invalid PEM key format");
        }

        var encodedKey = content
                .substring(
                        begin.length(),
                        content.length() - end.length())
                .replaceAll("\\s+", "");

        return Base64.getDecoder().decode(encodedKey);
    }

    private void validateKeyPair()
            throws GeneralSecurityException {

        if (privateKey.getModulus().bitLength() < 2048
                || publicKey.getModulus().bitLength() < 2048) {

            throw new IllegalArgumentException(
                    "RSA keys must have at least 2048 bits");
        }

        if (!privateKey.getModulus()
                .equals(publicKey.getModulus())) {

            throw new IllegalArgumentException(
                    "RSA private and public keys do not match");
        }

        var challenge = "northgate-key-validation"
                .getBytes(StandardCharsets.UTF_8);

        var signature = Signature.getInstance("SHA256withRSA");

        signature.initSign(privateKey);
        signature.update(challenge);

        var signedChallenge = signature.sign();

        signature.initVerify(publicKey);
        signature.update(challenge);

        if (!signature.verify(signedChallenge)) {

            throw new IllegalArgumentException(
                    "RSA key pair verification failed");
        }
    }

    public RSAPrivateKey getPrivateKey() {
        return privateKey;
    }

    public RSAPublicKey getPublicKey() {
        return publicKey;
    }

    public String getKeyId() {
        return keyId;
    }
}