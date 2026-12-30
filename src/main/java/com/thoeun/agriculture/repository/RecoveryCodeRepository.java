package com.thoeun.agriculture.repository;

import com.thoeun.agriculture.models.RecoveryCode;
import com.thoeun.agriculture.models.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface RecoveryCodeRepository extends JpaRepository<RecoveryCode, Long> {
    Optional<RecoveryCode> findByUserAndCodeHashAndUsedAtIsNull(User user, String codeHash);

    long countByUserAndUsedAtIsNull(User user);

    @Modifying
    @Query("delete from RecoveryCode c where c.user = :user")
    void deleteAllForUser(@Param("user") User user);
}
