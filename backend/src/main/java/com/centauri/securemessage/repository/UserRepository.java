package com.centauri.securemessage.repository;

import com.centauri.securemessage.entity.UserEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface UserRepository extends JpaRepository<UserEntity, String> {
    Optional<UserEntity> findByAddress(String address);
}
