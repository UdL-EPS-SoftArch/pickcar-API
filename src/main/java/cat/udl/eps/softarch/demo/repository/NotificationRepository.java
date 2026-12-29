package cat.udl.eps.softarch.demo.repository;

import cat.udl.eps.softarch.demo.domain.Notification;
import cat.udl.eps.softarch.demo.domain.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.PagingAndSortingRepository;
import org.springframework.data.repository.query.Param;
import org.springframework.data.rest.core.annotation.RepositoryRestResource;
import org.springframework.data.rest.core.annotation.RestResource;

import java.util.List;
import java.util.Optional;

/**
 * Notifications are visible to their recipient and to ADMINs. Only ADMINs can create them over
 * REST, and recipients can only mark them as read (see NotificationEventHandler). DELETE is not
 * exported.
 */
@RepositoryRestResource
public interface NotificationRepository extends CrudRepository<Notification, Long>, PagingAndSortingRepository<Notification, Long> {

    String OWNERSHIP_CLAUSE =
        "n.user.email = ?#{authentication.name} " +
        "OR ?#{hasRole('ADMIN')} = true";

    String MOST_RECENT_FIRST = " ORDER BY n.createdAt DESC, n.id DESC";

    /** Most recent first: a sort requested by the client only breaks the ties. */
    @Override
    @Query("SELECT n FROM Notification n WHERE " + OWNERSHIP_CLAUSE + MOST_RECENT_FIRST)
    Page<Notification> findAll(Pageable pageable);

    /**
     * The unread notifications sent to the caller, also if it is an ADMIN, most recent first.
     * Their count is page.totalElements. By channel, as each event is stored once per channel.
     */
    @Query("SELECT n FROM Notification n WHERE n.user.email = ?#{authentication.name} "
        + "AND n.readAt IS NULL AND n.channel = :channel" + MOST_RECENT_FIRST)
    Page<Notification> findUnread(@Param("channel") Notification.Channel channel, Pageable pageable);

    @Override
    @RestResource(exported = false)
    @Query("SELECT n FROM Notification n WHERE " + OWNERSHIP_CLAUSE)
    List<Notification> findAll(Sort sort);

    @Override
    @RestResource(exported = false)
    @Query("SELECT n FROM Notification n WHERE " + OWNERSHIP_CLAUSE)
    List<Notification> findAll();

    @Override
    @Query("SELECT n FROM Notification n WHERE n.id = :id AND (" + OWNERSHIP_CLAUSE + ")")
    Optional<Notification> findById(@Param("id") Long id);

    @Override
    @RestResource(exported = false)
    void deleteById(Long id);

    @Override
    @RestResource(exported = false)
    void delete(Notification notification);

    // Internal lookups for services and tests (no authentication context): not exposed over REST
    @RestResource(exported = false)
    Optional<Notification> findOneById(Long id);

    @RestResource(exported = false)
    List<Notification> findAllByTitle(String title);

    @RestResource(exported = false)
    List<Notification> findAllByUserOrderByCreatedAtDescIdDesc(User user);
}
