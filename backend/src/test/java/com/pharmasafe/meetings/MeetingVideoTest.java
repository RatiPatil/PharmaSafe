package com.pharmasafe.meetings;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pharmasafe.entity.User;
import java.security.*;
import java.time.Instant;
import java.util.Base64;
import org.junit.jupiter.api.Test;

class MeetingVideoTest {
  @Test
  void signedTicketHasExactRoomShortExpiryAndRoleSpecificModerator() throws Exception {
    var generator = KeyPairGenerator.getInstance("RSA");
    generator.initialize(2048);
    var pair = generator.generateKeyPair();
    String pem =
        "-----BEGIN PRIVATE KEY-----\n"
            + Base64.getEncoder().encodeToString(pair.getPrivate().getEncoded())
            + "\n-----END PRIVATE KEY-----";
    var json = new ObjectMapper();
    var video =
        new MeetingVideo(json, "vpaas-magic-cookie-test", "vpaas-magic-cookie-test/key", pem);
    assertTrue(video.ready());
    var user = new User("synthetic", "hash", "ROLE_COLLEGE_ADMIN");
    user.setId(4L);
    var meeting = new Meeting();
    meeting.roomId = "psExactPrivateRoom";
    meeting.endsAt = Instant.now().plusSeconds(3600);
    var ticket = video.ticket(meeting, user, false);
    String[] parts = ticket.get("jwt").toString().split("\\.");
    var claims = json.readTree(Base64.getUrlDecoder().decode(parts[1]));
    assertEquals(meeting.roomId, claims.path("room").asText());
    assertEquals("false", claims.path("context").path("user").path("moderator").asText());
    assertFalse(claims.path("context").path("room").path("regex").asBoolean());
    assertTrue(claims.path("exp").asLong() <= Instant.now().plusSeconds(300).getEpochSecond());
    assertFalse(ticket.toString().contains("PRIVATE KEY"));
    var verify = Signature.getInstance("SHA256withRSA");
    verify.initVerify(pair.getPublic());
    verify.update((parts[0] + "." + parts[1]).getBytes(java.nio.charset.StandardCharsets.US_ASCII));
    assertTrue(verify.verify(Base64.getUrlDecoder().decode(parts[2])));
    var host = video.ticket(meeting, user, true);
    assertEquals(
        "true",
        json.readTree(Base64.getUrlDecoder().decode(host.get("jwt").toString().split("\\.")[1]))
            .path("context")
            .path("user")
            .path("moderator")
            .asText());
  }

  @Test
  void missingConfigurationDoesNotFallBackToPublicRooms() {
    var video = new MeetingVideo(new ObjectMapper(), "", "", "");
    assertFalse(video.ready());
    assertThrows(
        org.springframework.web.server.ResponseStatusException.class,
        () -> video.ticket(new Meeting(), new User(), false));
  }
}
