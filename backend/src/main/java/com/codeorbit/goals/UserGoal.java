package com.codeorbit.goals;
import com.codeorbit.user.User;
import com.codeorbit.problem.Topic;
import jakarta.persistence.*;
import java.time.LocalDate;
import lombok.Getter;
import lombok.Setter;
@Entity @Getter @Setter @Table(name="user_goals")
public class UserGoal {
  public enum Type { DAILY, WEEKLY, TOPIC }
  public enum Status { ACTIVE, COMPLETED, EXPIRED }
  @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
  @ManyToOne(optional=false,fetch=FetchType.LAZY) private User user;
  @Enumerated(EnumType.STRING) @Column(nullable=false) private Type goalType;
  @ManyToOne(fetch=FetchType.LAZY) private Topic topic;
  @Column(nullable=false) private int targetValue;
  @Column(nullable=false) private LocalDate startDate;
  private LocalDate endDate;
  @Enumerated(EnumType.STRING) @Column(nullable=false) private Status status=Status.ACTIVE;
}
