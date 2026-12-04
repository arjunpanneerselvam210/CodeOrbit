package com.codeorbit.notification;
import com.codeorbit.user.User;
import jakarta.persistence.*;
import java.time.*;
import lombok.Getter;
import lombok.Setter;
@Entity @Getter @Setter @Table(name="reminder_settings",uniqueConstraints=@UniqueConstraint(columnNames="user_id"))
public class ReminderSettings {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 @OneToOne(optional=false,fetch=FetchType.LAZY) @JoinColumn(name="user_id") private User user;
 private boolean remindersEnabled=false;
 private LocalTime reminderTime=LocalTime.of(18,0);
 private boolean streakAlertEnabled=false;
 private LocalTime streakAlertTime=LocalTime.of(20,0);
 private boolean goalReminderEnabled=false;
 private LocalDate lastReminderDate,lastStreakAlertDate,lastGoalReminderDate;
}
