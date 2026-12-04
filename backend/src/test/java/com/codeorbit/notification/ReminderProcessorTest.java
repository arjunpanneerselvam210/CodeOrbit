package com.codeorbit.notification;
import java.time.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class ReminderProcessorTest {
 @Test void onceAfterTimeOnlyWithoutActivity(){var now=ZonedDateTime.parse("2026-12-03T18:05:00+05:30[Asia/Kolkata]");var time=LocalTime.of(18,0);assertTrue(ReminderProcessor.shouldSend(now,time,null,false));assertFalse(ReminderProcessor.shouldSend(now,LocalTime.of(19,0),null,false));assertFalse(ReminderProcessor.shouldSend(now,time,now.toLocalDate(),false));assertFalse(ReminderProcessor.shouldSend(now,time,null,true));assertTrue(ReminderProcessor.shouldSend(now,time,now.toLocalDate().minusDays(1),false));}
 @Test void midnightUsesLocalDate(){var now=Instant.parse("2026-12-03T19:00:00Z").atZone(ZoneId.of("Asia/Kolkata"));assertEquals(LocalDate.of(2026,12,4),now.toLocalDate());assertTrue(ReminderProcessor.shouldSend(now,LocalTime.MIDNIGHT,LocalDate.of(2026,12,3),false));}
}
