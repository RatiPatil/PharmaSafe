package com.pharmasafe.meetings;

import com.pharmasafe.entity.User;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "meeting_attendance")
public class MeetingAttendance {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  public Long id;

  @ManyToOne(fetch = FetchType.EAGER, optional = false)
  @JoinColumn(name = "meeting_id")
  public Meeting meeting;

  @ManyToOne(fetch = FetchType.EAGER, optional = false)
  @JoinColumn(name = "user_id")
  public User user;

  @Column(name = "session_id", nullable = false, length = 36)
  public String sessionId;

  @Column(name = "joined_at", nullable = false)
  public Instant joinedAt;

  @Column(name = "last_seen_at", nullable = false)
  public Instant lastSeenAt;

  @Column(name = "left_at", nullable = true)
  public Instant leftAt;

  @Column(name = "source", nullable = false, length = 32)
  public String source;
}
