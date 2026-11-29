package com.pharmasafe.meetings;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pharmasafe.entity.User;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Instant;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class MeetingVideo {
  private final String appId, keyId, pem;
  private final ObjectMapper json;

  public MeetingVideo(
      ObjectMapper json,
      @Value("${meetings.jaas.app-id:}") String appId,
      @Value("${meetings.jaas.key-id:}") String keyId,
      @Value("${meetings.jaas.private-key:}") String pem) {
    this.json = json;
    this.appId = appId;
    this.keyId = keyId;
    this.pem = pem;
  }

  private PrivateKey key() throws Exception {
    return KeyFactory.getInstance("RSA")
        .generatePrivate(
            new PKCS8EncodedKeySpec(
                Base64.getDecoder()
                    .decode(
                        pem.replace("\\n", "\n")
                            .replace("-----BEGIN PRIVATE KEY-----", "")
                            .replace("-----END PRIVATE KEY-----", "")
                            .replaceAll("\\s", ""))));
  }

  public boolean ready() {
    try {
      return appId.matches("vpaas-magic-cookie-[A-Za-z0-9]+")
          && keyId.startsWith(appId + "/")
          && key().getAlgorithm().equals("RSA");
    } catch (Exception e) {
      return false;
    }
  }

  private String b64(byte[] data) {
    return Base64.getUrlEncoder().withoutPadding().encodeToString(data);
  }

  public Map<String, Object> ticket(Meeting m, User u, boolean host) {
    if (!ready())
      throw new ResponseStatusException(
          HttpStatus.SERVICE_UNAVAILABLE,
          "Private video is not configured. Ask Super Admin to configure JaaS; scheduling and"
              + " invitations remain available.");
    try {
      long now = Instant.now().getEpochSecond();
      long expires = Math.min(now + 300, m.endsAt.getEpochSecond());
      var context =
          Map.of(
              "user",
              Map.of(
                  "id",
                  u.getId().toString(),
                  "name",
                  Objects.requireNonNullElse(u.getFullName(), u.getUsername()),
                  "moderator",
                  host ? "true" : "false"),
              "features",
              Map.of(
                  "recording",
                  false,
                  "livestreaming",
                  false,
                  "transcription",
                  false,
                  "outbound-call",
                  false),
              "room",
              Map.of("regex", false));
      var claims = new LinkedHashMap<String, Object>();
      claims.put("aud", "jitsi");
      claims.put("iss", "chat");
      claims.put("sub", appId);
      claims.put("room", m.roomId);
      claims.put("iat", now);
      claims.put("nbf", now - 10);
      claims.put("exp", expires);
      claims.put("context", context);
      String unsigned =
          b64(json.writeValueAsBytes(Map.of("alg", "RS256", "typ", "JWT", "kid", keyId)))
              + "."
              + b64(json.writeValueAsBytes(claims));
      var signer = Signature.getInstance("SHA256withRSA");
      signer.initSign(key());
      signer.update(unsigned.getBytes(StandardCharsets.US_ASCII));
      return Map.of(
          "domain",
          "8x8.vc",
          "scriptUrl",
          "https://8x8.vc/external_api.js",
          "roomName",
          appId + "/" + m.roomId,
          "jwt",
          unsigned + "." + b64(signer.sign()),
          "host",
          host,
          "expiresAt",
          Instant.ofEpochSecond(expires));
    } catch (Exception e) {
      throw new ResponseStatusException(
          HttpStatus.SERVICE_UNAVAILABLE,
          "Private video configuration is invalid; contact Super Admin.");
    }
  }
}
