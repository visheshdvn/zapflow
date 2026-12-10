package com.zapflow.internal.execution;

import com.zapflow.api.exception.PayloadSerializationException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.NullNode;
import tools.jackson.databind.node.ObjectNode;

import java.util.Map;
import java.util.Objects;

/**
 * Central Jackson 3 JSONB codec for workflow inputs, outputs, and {@code shared_context}.
 * Wired as a bean in {@code ZapflowAutoConfiguration} using the application's {@link JsonMapper}.
 */
public class JsonPayloadCodec {

	private static final String EMPTY_JSON_OBJECT = "{}";
	private static final String JSON_NULL = "null";

	private final JsonMapper jsonMapper;

	public JsonPayloadCodec(JsonMapper jsonMapper) {
		this.jsonMapper = Objects.requireNonNull(jsonMapper, "jsonMapper must not be null");
	}

	/**
	 * Serializes an arbitrary step input or output value into a JSON string.
	 */
	public String serialize(Object value) {
		if (value == null) {
			return JSON_NULL;
		}
		try {
			return jsonMapper.writeValueAsString(value);
		} catch (JacksonException ex) {
			throw new PayloadSerializationException(
					"Failed to serialize value of type " + value.getClass().getName(), ex
			);
		}
	}

	/**
	 * Deserializes a JSON string into the requested target type.
	 * Returns {@code null} when the JSON is {@code null}, blank, or JSON {@code null}.
	 */
	public <T> T deserialize(String json, Class<T> targetType) {
		Objects.requireNonNull(targetType, "targetType must not be null");
		if (json == null || json.isBlank()) {
			return null;
		}
		try {
			return jsonMapper.readValue(json, targetType);
		} catch (JacksonException ex) {
			throw new PayloadSerializationException(
					"Failed to deserialize JSON into " + targetType.getName(), ex
			);
		}
	}

	/**
	 * Parses a persisted {@code shared_context} JSONB string into a mutable {@link ObjectNode}.
	 * Returns an empty {@link ObjectNode} if the input is {@code null}, blank, or JSON {@code null}.
	 */
	public ObjectNode readObjectNode(String json) {
		if (json == null || json.isBlank()) {
			return jsonMapper.createObjectNode();
		}
		try {
			JsonNode root = jsonMapper.readTree(json);
			if (root == null || root.isNull() || root.isMissingNode()) {
				return jsonMapper.createObjectNode();
			}
			if (root instanceof ObjectNode objectNode) {
				return objectNode;
			}
			throw new PayloadSerializationException(
					"Expected JSON object for shared_context, but found " + root.getNodeType()
			);
		} catch (JacksonException ex) {
			throw new PayloadSerializationException("Failed to parse shared_context JSON", ex);
		}
	}

	/**
	 * Converts a client-supplied initial context map into an {@link ObjectNode},
	 * rejecting {@code null} or blank keys.
	 */
	public ObjectNode fromMap(Map<String, ?> entries) {
		ObjectNode node = jsonMapper.createObjectNode();
		if (entries == null || entries.isEmpty()) {
			return node;
		}
		for (Map.Entry<String, ?> entry : entries.entrySet()) {
			String key = entry.getKey();
			if (key == null || key.isBlank()) {
				throw new IllegalArgumentException("Context key must not be null or blank");
			}
			node.set(key, toJsonNode(entry.getValue()));
		}
		return node;
	}

	/**
	 * Serializes a client-supplied initial context map directly into a JSON object string
	 * suitable for persisting into {@code workflow_instances.shared_context}.
	 */
	public String serializeInitialContext(Map<String, ?> initialContext) {
		if (initialContext == null || initialContext.isEmpty()) {
			return EMPTY_JSON_OBJECT;
		}
		return writeObjectNode(fromMap(initialContext));
	}

	/**
	 * Serializes an {@link ObjectNode} into a JSON string.
	 */
	public String writeObjectNode(ObjectNode node) {
		if (node == null || node.isEmpty()) {
			return EMPTY_JSON_OBJECT;
		}
		try {
			return jsonMapper.writeValueAsString(node);
		} catch (JacksonException ex) {
			throw new PayloadSerializationException("Failed to serialize shared_context ObjectNode", ex);
		}
	}

	/**
	 * Converts a Java value into a Jackson {@link JsonNode} (or {@link NullNode} if {@code null}).
	 */
	public JsonNode toJsonNode(Object value) {
		if (value == null) {
			return NullNode.getInstance();
		}
		try {
			return jsonMapper.valueToTree(value);
		} catch (JacksonException ex) {
			throw new PayloadSerializationException(
					"Failed to convert value of type " + value.getClass().getName() + " to JsonNode", ex
			);
		}
	}

	/**
	 * Converts a {@link JsonNode} into the requested Java type.
	 * Uses Jackson 3's {@code treeToValue(JsonNode, Class)} overload.
	 */
	public <T> T fromJsonNode(JsonNode node, Class<T> targetType) {
		Objects.requireNonNull(targetType, "targetType must not be null");
		if (node == null || node.isNull() || node.isMissingNode()) {
			return null;
		}
		try {
			return jsonMapper.treeToValue(node, targetType);
		} catch (JacksonException ex) {
			throw new PayloadSerializationException(
					"Failed to convert JSON node into " + targetType.getName(), ex
			);
		}
	}

	public ObjectNode emptyObjectNode() {
		return jsonMapper.createObjectNode();
	}
}