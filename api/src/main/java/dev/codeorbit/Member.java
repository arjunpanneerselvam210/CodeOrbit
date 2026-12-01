package dev.codeorbit;

import jakarta.persistence.*;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

@Entity
class Member {
  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  UUID id;

  String username;
  String passwordHash;
  String displayName;
  String email;
  String zone;
  Integer age;
  String contact;

  void update(Accounts.Profile profile) {
    username = profile.username();
    displayName = profile.displayName();
    email = profile.email();
    zone = profile.zone();
    age = profile.age();
    contact = profile.contact();
  }

  Accounts.Profile profile() {
    return new Accounts.Profile(username, displayName, email, zone, age, contact);
  }
}

interface MemberRepository extends JpaRepository<Member, UUID> {}
