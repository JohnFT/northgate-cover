package com.northgate.simple.repository;

import static com.northgate.simple.repository.Sql.ts;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import com.northgate.simple.bean.entity.User;
import com.northgate.simple.mapper.UserMapper;

@Repository
public class UserRepository {

    private final NamedParameterJdbcTemplate jdbc;

    public UserRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(User u) {
        jdbc.update("""
                INSERT INTO users (id, username, email, first_name, last_name, password_hash, roles, active,
                    must_change_password, created_at)
                VALUES (:id, :username, :email, :firstName, :lastName, :hash, :roles, :active, :mustChange,
                    :createdAt)
                """, new MapSqlParameterSource().addValue("id", u.id()).addValue("username", u.username())
                .addValue("email", u.email()).addValue("firstName", u.firstName())
                .addValue("lastName", u.lastName()).addValue("hash", u.passwordHash()).addValue("roles", u.roles())
                .addValue("active", u.active()).addValue("mustChange", u.mustChangePassword())
                .addValue("createdAt", ts(u.createdAt())));
    }

    public long count() {
        return jdbc.getJdbcTemplate().queryForObject("SELECT count(*) FROM users", Long.class);
    }

    public Optional<User> findByLogin(String login) {
        return jdbc.query("SELECT * FROM users WHERE lower(username) = lower(:login) OR lower(email) = lower(:login)",
                new MapSqlParameterSource("login", login), UserMapper.ROW).stream().findFirst();
    }

    public Optional<User> findById(UUID id) {
        return jdbc.query("SELECT * FROM users WHERE id = :id", new MapSqlParameterSource("id", id), UserMapper.ROW)
                .stream().findFirst();
    }

    public boolean existsByUsernameOrEmail(String username, String email) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM users WHERE lower(username) = lower(:username)
                    OR (:email IS NOT NULL AND lower(email) = lower(:email)))
                """, new MapSqlParameterSource().addValue("username", username).addValue("email", email),
                Boolean.class));
    }

    public List<User> findAll() {
        return jdbc.query("SELECT * FROM users ORDER BY username", UserMapper.ROW);
    }

    public void updatePassword(UUID id, String hash, boolean mustChange) {
        jdbc.update("UPDATE users SET password_hash = :hash, must_change_password = :mustChange WHERE id = :id",
                new MapSqlParameterSource().addValue("id", id).addValue("hash", hash)
                        .addValue("mustChange", mustChange));
    }

    public void setActive(UUID id, boolean active) {
        jdbc.update("UPDATE users SET active = :active WHERE id = :id",
                new MapSqlParameterSource().addValue("id", id).addValue("active", active));
    }

    /** Full names by id, for "created by" / "reviewed by" columns. Unknown ids are left out. */
    public Map<UUID, String> fullNames(Collection<UUID> ids) {
        var wanted = ids.stream().filter(Objects::nonNull).distinct().toList();
        var names = new HashMap<UUID, String>();
        if (wanted.isEmpty()) {
            return names;
        }
        jdbc.query("SELECT * FROM users WHERE id IN (:ids)", new MapSqlParameterSource("ids", wanted),
                UserMapper.ROW).forEach(u -> names.put(u.id(), u.fullName()));
        return names;
    }
}
