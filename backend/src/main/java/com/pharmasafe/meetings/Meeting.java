package com.pharmasafe.meetings;

import com.pharmasafe.education.EduCollege;
import com.pharmasafe.entity.User;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.*;

@Entity
@Table(name = "meetings")
public class Meeting {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  public Long id;

  @Column(name = "public_id", nullable = false, length = 36)
  public String publicId;

  @Column(name = "title", nullable = false, length = 160)
  public String title;

  @Column(name = "description", nullable = false, length = 4000)
  public String description;

  @Column(name = "agenda", nullable = false, length = 4000)
  public String agenda;

  @Column(name = "instructions", nullable = false, length = 2000)
  public String instructions;

  @ManyToOne(fetch = FetchType.EAGER, optional = false)
  @JoinColumn(name = "organizer_id")
  public User organizer;

  @Column(name = "organizer_name", nullable = false, length = 180)
  public String organizerName;

  @Column(name = "organizer_role", nullable = false, length = 32)
  public String organizerRole;

  @ManyToOne(fetch = FetchType.EAGER, optional = true)
  @JoinColumn(name = "college_id")
  public EduCollege college;

  @Column(name = "domain", nullable = true, length = 32)
  public String domain;

  @Column(name = "starts_at", nullable = false)
  public Instant startsAt;

  @Column(name = "ends_at", nullable = false)
  public Instant endsAt;

  @Column(name = "time_zone", nullable = false, length = 64)
  public String timeZone;

  @Column(name = "meeting_type", nullable = false, length = 16)
  public String meetingType;

  @Column(name = "provider", nullable = false, length = 16)
  public String provider;

  @Column(name = "external_url", length = 1000)
  public String externalUrl;

  @ElementCollection
  @CollectionTable(name = "meeting_target_colleges", joinColumns = @JoinColumn(name = "meeting_id"))
  @Column(name = "college_id")
  public Set<Long> targetCollegeIds = new HashSet<>();

  @Column(name = "room_id", nullable = false, length = 64)
  public String roomId;

  @Column(name = "status", nullable = false, length = 16)
  public String status;

  @Column(name = "host_approval", nullable = false)
  public boolean hostApproval;

  @Column(name = "created_at", nullable = false)
  public Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  public Instant updatedAt;

  @Version
  @Column(name = "row_version", nullable = false)
  public long rowVersion;
}
