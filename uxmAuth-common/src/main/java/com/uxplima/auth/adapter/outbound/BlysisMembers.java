package com.uxplima.auth.adapter.outbound;

import java.security.SecureRandom;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import com.uxplima.auth.domain.hash.PasswordHash;
import com.uxplima.auth.domain.name.PlayerName;
import com.uxplima.uxmlib.storage.sql.Database;
import com.uxplima.uxmlib.storage.sql.TxSql;
import org.jspecify.annotations.Nullable;

final class BlysisMembers {

    private static final String COLUMNS =
            "\"id\", \"username\", \"password\", \"isBanned\", \"isDeleted\", \"createdAt\"";
    private static final String BY_NAME = "SELECT " + COLUMNS + " FROM \"User\" WHERE LOWER(\"username\") = LOWER(?)";
    private static final String BY_ID = "SELECT " + COLUMNS + " FROM \"User\" WHERE \"id\" = ?";
    private static final String ROLE = "SELECT \"id\" FROM \"Role\" WHERE \"name\" = ?";
    private static final String ADD = "INSERT INTO \"User\" (\"id\", \"email\", \"username\", \"password\", \"locale\","
            + " \"currency\", \"createdAt\", \"updatedAt\", \"roleId\") VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";
    private static final String ADD_ROLE =
            "INSERT INTO \"UserRole\" (\"id\", \"userId\", \"roleId\", \"source\") VALUES (?, ?, ?, ?)";
    private static final String REPLACE = "UPDATE \"User\" SET \"password\" = ?, \"updatedAt\" = ?"
            + " WHERE \"id\" = ? AND \"password\" = ? AND \"isDeleted\" = FALSE";
    private static final String WRITE =
            "UPDATE \"User\" SET \"password\" = ?, \"updatedAt\" = ? WHERE \"id\" = ? AND \"isDeleted\" = FALSE";
    private static final String TABLES = "SELECT " + COLUMNS + " FROM \"User\" WHERE 1 = 0";

    static final String SOURCE = "uxmauth";

    private static final String ID_PREFIX = "uxm";

    private static final char[] ID_LETTERS = "0123456789abcdefghijklmnopqrstuvwxyz".toCharArray();
    private static final int ID_LENGTH = 22;
    private static final SecureRandom RANDOM = new SecureRandom();

    record Member(
            String id,
            String username,
            @Nullable String password,
            boolean banned,
            boolean deleted,
            @Nullable Instant createdAt) {

        Member {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(username, "username");
        }

        boolean hasPassword() {
            return !deleted && password != null && !password.isEmpty();
        }

        boolean closed() {
            return banned || deleted;
        }
    }

    record Named(Optional<Member> member, boolean taken) {
        Named {
            Objects.requireNonNull(member, "member");
        }
    }

    record Joining(String email, String locale, String currency, String role) {
        Joining {
            Objects.requireNonNull(email, "email");
            Objects.requireNonNull(locale, "locale");
            Objects.requireNonNull(currency, "currency");
            Objects.requireNonNull(role, "role");
        }
    }

    private final Database database;

    BlysisMembers(Database database) {
        this.database = Objects.requireNonNull(database, "database");
    }

    Optional<String> check(String role) {
        database.inTransaction(sql -> sql.query(TABLES, statement -> {}, BlysisMembers::read));
        if (roleId(role).isEmpty()) {
            return Optional.of("blysis.member-role is " + role + ", and the website has no role of that name: a"
                    + " member who registers in game gets no role until it is made on the website.");
        }
        return Optional.empty();
    }

    Named named(PlayerName name) {
        List<Member> found = database.transaction(sql -> byName(sql, name.value()));
        Optional<Member> exact = found.stream()
                .filter(member -> member.username().equals(name.value()))
                .findFirst();
        Optional<Member> member = exact.isPresent() || found.size() != 1 ? exact : Optional.of(found.getFirst());
        return new Named(member, !found.isEmpty());
    }

    Optional<Member> byId(String id) {
        return database.transaction(
                sql -> sql.queryFirst(BY_ID, statement -> statement.setString(1, id), BlysisMembers::read));
    }

    Optional<String> add(PlayerName name, PasswordHash password, Joining joining, Instant at) {
        String id = freshId();
        return database.transaction(sql -> {
            if (!byName(sql, name.value()).isEmpty()) {
                return Optional.<String>empty();
            }
            Optional<String> role =
                    sql.queryFirst(ROLE, statement -> statement.setString(1, joining.role()), row -> row.getString(1));
            sql.update(ADD, statement -> {
                statement.setString(1, id);
                statement.setString(2, joining.email());
                statement.setString(3, name.value());
                statement.setString(4, password.encoded());
                statement.setString(5, joining.locale());
                statement.setString(6, joining.currency());
                setTime(statement, 7, at);
                setTime(statement, 8, at);
                if (role.isPresent()) {
                    statement.setString(9, role.get());
                } else {
                    statement.setNull(9, Types.VARCHAR);
                }
            });
            if (role.isPresent()) {
                sql.update(ADD_ROLE, statement -> {
                    statement.setString(1, freshId());
                    statement.setString(2, id);
                    statement.setString(3, role.get());
                    statement.setString(4, SOURCE);
                });
            }
            return Optional.of(id);
        });
    }

    boolean replace(String id, String expected, PasswordHash fresh, Instant at) {
        return database.transaction(sql -> sql.update(REPLACE, statement -> {
                    statement.setString(1, fresh.encoded());
                    setTime(statement, 2, at);
                    statement.setString(3, id);
                    statement.setString(4, expected);
                }))
                == 1;
    }

    boolean write(String id, PasswordHash fresh, Instant at) {
        return database.transaction(sql -> sql.update(WRITE, statement -> {
                    statement.setString(1, fresh.encoded());
                    setTime(statement, 2, at);
                    statement.setString(3, id);
                }))
                == 1;
    }

    private Optional<String> roleId(String role) {
        return database.transaction(
                sql -> sql.queryFirst(ROLE, statement -> statement.setString(1, role), row -> row.getString(1)));
    }

    private static List<Member> byName(TxSql sql, String name) {
        return sql.query(BY_NAME, statement -> statement.setString(1, name), BlysisMembers::read);
    }

    private static Member read(ResultSet row) throws SQLException {
        LocalDateTime created = row.getObject("createdAt", LocalDateTime.class);
        return new Member(
                row.getString("id"),
                row.getString("username"),
                row.getString("password"),
                row.getBoolean("isBanned"),
                row.getBoolean("isDeleted"),
                created == null ? null : created.toInstant(ZoneOffset.UTC));
    }

    private static void setTime(PreparedStatement statement, int column, Instant at) throws SQLException {
        statement.setObject(column, LocalDateTime.ofInstant(at, ZoneOffset.UTC));
    }

    private static String freshId() {
        StringBuilder id = new StringBuilder(ID_PREFIX);
        for (int at = 0; at < ID_LENGTH; at++) {
            id.append(ID_LETTERS[RANDOM.nextInt(ID_LETTERS.length)]);
        }
        return id.toString();
    }
}
