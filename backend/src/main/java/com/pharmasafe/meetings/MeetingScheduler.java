package com.pharmasafe.meetings;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.*;

@Configuration
@EnableScheduling
@ConditionalOnProperty(
    name = "meetings.scheduler.enabled",
    havingValue = "true",
    matchIfMissing = true)
public class MeetingScheduler {
  private final MeetingService service;

  public MeetingScheduler(MeetingService service) {
    this.service = service;
  }

  @Scheduled(fixedDelay = 30000, initialDelay = 60000)
  public void maintain() {
    service.maintenance();
  }
}
