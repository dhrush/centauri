package com.centauri.securemessage;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface MessageRepository extends JpaRepository<MessageEntity, Long> {
    List<MessageEntity> findAllByExternalId(String externalId);

    boolean existsBySeedRecordId(String seedRecordId);
}
