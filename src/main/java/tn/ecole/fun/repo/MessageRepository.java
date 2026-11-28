package tn.ecole.fun.repo;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import tn.ecole.fun.model.AppUser;
import tn.ecole.fun.model.Message;
import tn.ecole.fun.model.School;

import java.util.List;
import java.util.Optional;

public interface MessageRepository extends JpaRepository<Message, Long> {
    /** Jamais de findById() nu : un message se lit toujours avec son école. */
    Optional<Message> findByIdAndSchool(Long id, School school);

    @Query("""
            select m from Message m
            where m.recipient = :recipient
              and m.school = :school
              and m.sender.school = :school
              and m.recipient.school = :school
              and m.draft = false
              and m.hiddenByRecipient = false
            order by m.sentAt desc
            """)
    List<Message> findInboxByRecipientAndSchool(@Param("recipient") AppUser recipient,
                                                @Param("school") School school);

    @Query("""
            select m from Message m
            where m.sender = :sender
              and m.school = :school
              and m.sender.school = :school
              and m.recipient.school = :school
              and m.draft = false
            order by m.sentAt desc
            """)
    List<Message> findSentBySenderAndSchool(@Param("sender") AppUser sender,
                                            @Param("school") School school);

    @Query("""
            select m from Message m
            where m.sender = :sender
              and m.school = :school
              and m.sender.school = :school
              and m.recipient.school = :school
              and m.draft = true
            order by m.id desc
            """)
    List<Message> findDraftsBySenderAndSchool(@Param("sender") AppUser sender,
                                              @Param("school") School school);

    @Query("""
            select m from Message m
            where m.recipient = :recipient
              and m.school = :school
              and m.sender.school = :school
              and m.recipient.school = :school
            """)
    List<Message> findByRecipientAndSchool(@Param("recipient") AppUser recipient,
                                           @Param("school") School school);

    @Query("""
            select count(m) from Message m
            where m.recipient = :recipient
              and m.school = :school
              and m.sender.school = :school
              and m.recipient.school = :school
              and m.draft = false
              and m.hiddenByRecipient = false
              and m.readByRecipient = false
            """)
    long countUnreadByRecipientAndSchool(@Param("recipient") AppUser recipient,
                                         @Param("school") School school);
}
