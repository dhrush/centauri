package com.centauri.securemessage;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.Instant;
import java.util.List;

public interface MessageRepository extends JpaRepository<MessageEntity, Long> {
    List<MessageEntity> findAllByExternalId(String externalId);

    boolean existsBySeedRecordId(String seedRecordId);

    List<MessageEntity> findAllByToAddress(String toAddress);

    List<MessageEntity> findAllByFromAddress(String fromAddress);

    /** Changes nothing unless the message is still SENT, so it cannot overwrite a newer status. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update MessageEntity m
               set m.status = com.centauri.securemessage.MessageStatus.DELIVERED,
                   m.deliveredAt = :at, m.deliveredAtText = :atText
             where m.id = :id and m.status = com.centauri.securemessage.MessageStatus.SENT""")
    int markDelivered(@Param("id") Long id, @Param("at") Instant at, @Param("atText") String atText);
}
