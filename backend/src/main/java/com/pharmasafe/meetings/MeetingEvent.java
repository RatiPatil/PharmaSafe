package com.pharmasafe.meetings;

import com.pharmasafe.entity.User;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "meeting_events")
public class MeetingEvent {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  public Long id;

  @ManyToOne(fetch = FetchType.EAGER, optional = false)
  @JoinColumn(name = "meeting_id")
  public Meeting meeting;

  @ManyToOne(fetch = FetchType.EAGER, optional = false)
  @JoinColumn(name = "actor_id")
  public User actor;

  @Column(name = "action", nullable = false, length = 32)
  public String action;

  @Column(name = "detail", nullable = false, length = 4000)
  public String detail;

  @Column(name = "created_at", nullable = false)
  public Instant createdAt;
}
