package dev.vlaship.ai.proposal.assistant.repository;

import dev.vlaship.ai.proposal.assistant.model.Message;
import dev.vlaship.ai.proposal.assistant.model.SessionTraceEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class ChatMemoryRepository {

    private static final RowMapper<Message> CHAT_MESSAGE_ROW_MAPPER = new ChatMessageRowMapper();
    private static final RowMapper<SessionTraceEvent> TRACE_EVENT_ROW_MAPPER = new TraceEventRowMapper();

    private final NamedParameterJdbcTemplate jdbcTemplate;

    public List<Message> findByConversationId(UUID conversationId) {
        return jdbcTemplate.query(
                """
                        select role, content, ts
                        from (
                            select type as role, content, timestamp as ts
                            from spring_ai_chat_memory
                            where conversation_id = :conversationId
                            union all
                            select message_type, message_content, "timestamp"
                            from ai_session_event
                            where session_id = :conversationId
                              and event_type = 'MESSAGE'
                              and synthetic = false
                              and message_type is not null
                              and message_content is not null
                        ) history
                        order by ts;
                        """,
                new MapSqlParameterSource("conversationId", conversationId.toString()),
                CHAT_MESSAGE_ROW_MAPPER
        );
    }

    public List<SessionTraceEvent> findTraceEvents(UUID conversationId) {
        return jdbcTemplate.query(
                """
                        select seq,
                               id,
                               "timestamp",
                               event_type,
                               message_type,
                               message_content,
                               payload,
                               synthetic,
                               metadata
                        from ai_session_event
                        where session_id = :conversationId
                        order by seq, "timestamp"
                        """,
                new MapSqlParameterSource("conversationId", conversationId.toString()),
                TRACE_EVENT_ROW_MAPPER
        );
    }

    private static final class ChatMessageRowMapper implements RowMapper<Message> {

        @Override
        public Message mapRow(ResultSet rs, int rowNum) throws SQLException {
            var type = rs.getString("role");
            var content = rs.getString("content");
            var timestamp = rs.getTimestamp("ts");

            if (type == null || content == null || timestamp == null) {
                throw new SQLException("Chat memory rows must have non-null type, content, and timestamp");
            }

            return new Message(type, content, timestamp.toInstant());
        }
    }

    private static final class TraceEventRowMapper implements RowMapper<SessionTraceEvent> {

        @Override
        public SessionTraceEvent mapRow(ResultSet rs, int rowNum) throws SQLException {
            var timestamp = rs.getTimestamp("timestamp");
            if (timestamp == null) {
                throw new SQLException("ai_session_event.timestamp must be non-null");
            }
            var id = rs.getString("id");
            var eventType = rs.getString("event_type");
            var payload = rs.getString("payload");
            var metadata = rs.getString("metadata");
            if (id == null || eventType == null || payload == null || metadata == null) {
                throw new SQLException("ai_session_event id, event_type, payload, and metadata must be non-null");
            }
            return new SessionTraceEvent(
                    rs.getLong("seq"),
                    id,
                    timestamp.toInstant(),
                    eventType,
                    rs.getString("message_type"),
                    rs.getString("message_content"),
                    payload,
                    rs.getBoolean("synthetic"),
                    metadata
            );
        }
    }
}
