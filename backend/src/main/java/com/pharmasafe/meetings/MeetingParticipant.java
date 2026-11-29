package com.pharmasafe.meetings;

import com.pharmasafe.entity.User;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "meeting_participants")
public class MeetingParticipant {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  public Long id;

  @ManyToOne(fetch = FetchType.EAGER, optional = false)
  @JoinColumn(name = "meeting_id")
  public Meeting meeting;

  @ManyToOne(fetch = FetchType.EAGER, optional = false)
  @JoinColumn(name = "user_id")
  public User user;

  @Column(name = "name_snapshot", nullable = false, length = 180)
  public String name;

  @Column(name = "role_snapshot", nullable = false, length = 32)
  public String role;

  @Column(name = "admission", nullable = false, length = 16)
  public String admission;

  @Column(name = "invited_at", nullable = false)
  public Instant invitedAt;
}
