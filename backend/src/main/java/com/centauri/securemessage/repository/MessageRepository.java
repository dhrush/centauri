package com.centauri.securemessage.repository;

import com.centauri.securemessage.entity.MessageEntity;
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

    /**
     * Expires every message still SENT that was sent before the cutoff. A message with no usable sent time
     * never matches, because its age is unknown.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update MessageEntity m
               set m.status = com.centauri.securemessage.entity.MessageStatus.EXPIRED
             where m.status = com.centauri.securemessage.entity.MessageStatus.SENT and m.sentAt < :cutoff""")
    int expireSentBefore(@Param("cutoff") Instant cutoff);

    /** The same rule for one message. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update MessageEntity m
               set m.status = com.centauri.securemessage.entity.MessageStatus.EXPIRED
             where m.id = :id and m.status = com.centauri.securemessage.entity.MessageStatus.SENT
               and m.sentAt < :cutoff""")
    int expireIfSentBefore(@Param("id") Long id, @Param("cutoff") Instant cutoff);

    /** Changes nothing unless the message is still SENT, so it cannot overwrite a newer status. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update MessageEntity m
               set m.status = com.centauri.securemessage.entity.MessageStatus.DELIVERED,
                   m.deliveredAt = :at, m.deliveredAtText = :atText
             where m.id = :id and m.status = com.centauri.securemessage.entity.MessageStatus.SENT""")
    int markDelivered(@Param("id") Long id, @Param("at") Instant at, @Param("atText") String atText);
}
