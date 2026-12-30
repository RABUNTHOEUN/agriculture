package com.thoeun.agriculture.repository;

import com.thoeun.agriculture.models.PasskeyCredential;
import com.thoeun.agriculture.models.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PasskeyCredentialRepository extends JpaRepository<PasskeyCredential, Long> {
    Optional<PasskeyCredential> findByCredentialId(String credentialId);

    List<PasskeyCredential> findByUserOrderByCreatedAtAsc(User user);

    Optional<PasskeyCredential> findByPasskeyIdAndUser(Long passkeyId, User user);

    @Modifying
    @Query("delete from PasskeyCredential p where p.user = :user")
    void deleteAllForUser(@Param("user") User user);
}
