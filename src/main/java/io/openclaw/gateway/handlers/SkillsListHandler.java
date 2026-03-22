package io.openclaw.gateway.handlers;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.openclaw.gateway.ClientConnection;
import io.openclaw.gateway.RpcHandler;
import io.openclaw.protocol.FrameCodec;
import io.openclaw.skill.LoadedSkill;
import io.openclaw.skill.SkillRegistry;

/**
 * RPC handler for {@code skills.list}.
 *
 * <p>Returns:
 * <pre>
 * {
 *   "skills": [
 *     { "name": "calendar", "description": "...", "source": "/path/to/calendar.md" }
 *   ],
 *   "count": 1
 * }
 * </pre>
 */
public class SkillsListHandler implements RpcHandler {

    private final SkillRegistry registry;

    public SkillsListHandler(SkillRegistry registry) {
        this.registry = registry;
    }

    @Override
    public Object handle(ClientConnection conn, JsonNode params) {
        ObjectNode result = FrameCodec.mapper().createObjectNode();
        ArrayNode  array  = result.putArray("skills");

        for (LoadedSkill skill : registry.getAllMarkdownSkills()) {
            ObjectNode node = FrameCodec.mapper().createObjectNode();
            node.put("name",        skill.meta().name());
            node.put("description", skill.meta().description());
            node.put("priority",    skill.priority());
            if (skill.source() != null) {
                node.put("source", skill.source().toString());
            }
            array.add(node);
        }

        result.put("count", registry.getAllMarkdownSkills().size());
        return result;
    }
}
