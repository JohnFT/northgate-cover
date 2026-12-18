package com.northgate.simple.identity.common.repository;

import com.northgate.simple.identity.common.entity.User;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<User, UUID> {

    @Query("SELECT u FROM User u WHERE lower(u.username) = lower(:login) OR lower(u.email) = lower(:login)")
    Optional<User> findByLogin(@Param("login") String login);

    boolean existsByUsernameIgnoreCase(String username);

    boolean existsByEmailIgnoreCase(String email);

    List<User> findAllByOrderByUsername();

    default boolean existsByUsernameOrEmail(String username, String email) {
        return existsByUsernameIgnoreCase(username) || (email != null && existsByEmailIgnoreCase(email));
    }

    /** Full names by id, for "created by" / "reviewed by". Unknown ids are left out. */
    default Map<UUID, String> fullNames(Collection<UUID> ids) {
        var wanted = ids.stream().filter(Objects::nonNull).distinct().toList();
        if (wanted.isEmpty()) {
            return Map.of();
        }
        return findAllById(wanted).stream().collect(Collectors.toMap(User::id, User::fullName));
    }
}
