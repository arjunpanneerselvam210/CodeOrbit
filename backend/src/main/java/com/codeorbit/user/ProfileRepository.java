package com.codeorbit.user;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ProfileRepository extends JpaRepository<UserProfile, Long> {
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select p from UserProfile p where p.user.id = :id")
    UserProfile lockByUserId(long id);
    UserProfile findByUserId(Long userId);
}
