package com.zapflow.internal.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.*;

import com.zapflow.api.WorkflowStatus;
import com.zapflow.internal.interfaces.WorkflowClientRepository;
import com.zapflow.internal.interfaces.WorkflowWorkerRepository;
import com.zapflow.internal.models.LeaseKey;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;

import static com.zapflow.internal.persistence.WorkflowDatabaseQueries.*;

/**
 * Single persistence boundary for all SQL operations against {@code workflow_instances}.
 */
public class WorkflowInstanceRepository implements WorkflowWorkerRepository, WorkflowClientRepository
{

	private static final RowMapper<WorkflowInstanceRecord> ROW_MAPPER = WorkflowInstanceRepository::mapRow;

	private final JdbcClient jdbcClient;

	public WorkflowInstanceRepository(JdbcClient jdbcClient)
	{
		this.jdbcClient = Objects.requireNonNull(jdbcClient, "jdbcClient must not be null");
	}

	//////////////////////////////////////
	// client methods
	//////////////////////////////////////
	/**
	 * Inserts a new workflow instance in {@code PENDING} state. Participates in any active
	 * caller {@code @Transactional} boundary (Transactional Outbox).
	 *
	 * @param workflowName      unique workflow definition name
	 * @param workflowVersion   workflow definition version string
	 * @param entryStep         initial step name to execute
	 * @param sharedContextJson serialized JSON object for {@code shared_context} (may be {@code null})
	 * @param scheduledAt       optional {@code scheduled_at} timestamp (may be {@code null} for immediate execution)
	 * @return the generated workflow instance ID
	 */
	@Override
	public UUID insert(String workflowName, String workflowVersion, String entryStep, String sharedContextJson, Instant scheduledAt)
	{
		requireNonBlank(workflowName, "workflowName");
		requireNonBlank(workflowVersion, "workflowVersion");
		requireNonBlank(entryStep, "entryStep");

		OffsetDateTime scheduledParam = (scheduledAt != null) ? scheduledAt.atOffset(ZoneOffset.UTC) : null;

		UUID id = UUID.randomUUID();
		String trimmed = sharedContextJson != null ? sharedContextJson.trim() : "";
		String contextParam = (trimmed.isEmpty() || "null".equals(trimmed)) ? "{}" : trimmed;

		jdbcClient.sql(INSERT_WORKFLOW_SQL)
				  .param("id", id)
				  .param("workflowName", workflowName)
				  .param("workflowVersion", workflowVersion)
				  .param("currentStep", entryStep)
				  .param("sharedContext", contextParam, Types.VARCHAR)
				  .param("scheduledAt", scheduledParam, Types.TIMESTAMP_WITH_TIMEZONE)
				  .update();

		return id;
	}

	@Override
	public Optional<WorkflowInstanceRecord> findById(UUID id)
	{
		Objects.requireNonNull(id, "id must not be null");

		return jdbcClient.sql(FIND_BY_ID_SQL)
						 .param("id", id)
						 .query(ROW_MAPPER)
						 .optional();
	}

	@Override
	public boolean cancel(UUID workflowId)
	{
		Objects.requireNonNull(workflowId, "workflowId must not be null");

		int updatedRows = jdbcClient.sql(CANCEL_WORKFLOW_SQL)
									.param("workflowId", workflowId)
									.update();
		return updatedRows > 0;
	}

	//////////////////////////////////////
	// worker methods
	//////////////////////////////////////

	/**
	 * Atomically claims up to {@code batchSize} workflow instances that are either
	 * {@code PENDING} (with {@code scheduled_at <= NOW()}) or {@code RUNNING} with an
	 * expired lease ({@code locked_until < NOW()}), filtered to {@code workflowNames}.
	 *
	 * @param workerId      unique identifier of the claiming worker/pod
	 * @param leaseDuration lease duration applied to {@code locked_until}
	 * @param batchSize     maximum number of instances to claim
	 * @param workflowNames registered workflow names eligible to be claimed by this worker
	 *
	 * @return the claimed and newly fenced workflow instance records
	 */
	@Override
	public List<WorkflowInstanceRecord> claimTasks(
			String workerId,
			Duration leaseDuration,
			int batchSize,
			Collection<String> workflowNames
	)
	{
		requireNonBlank(workerId, "workerId");
		validateLeaseDuration(leaseDuration);
		if(batchSize <= 0) {
			throw new IllegalArgumentException("batchSize must be positive");
		}
		if(workflowNames == null || workflowNames.isEmpty()) {
			return List.of();
		}

		return jdbcClient.sql(CLAIM_BATCH_SQL)
						 .param("workerId", workerId)
						 .param("leaseMillis", leaseDuration.toMillis())
						 .param("batchSize", batchSize)
						 .param("workflowNames", workflowNames)
						 .query(ROW_MAPPER)
						 .list();
	}

	@Override
	public List<LeaseKey> sendHeartbeat(List<LeaseKey> activeLeases, Duration leaseDuration) {
		Objects.requireNonNull(leaseDuration, "leaseDuration must not be null");
		if (leaseDuration.isZero() || leaseDuration.isNegative()) {
			throw new IllegalArgumentException("leaseDuration must be positive");
		}
		if (activeLeases == null || activeLeases.isEmpty()) {
			return List.of();
		}

		int size = activeLeases.size();
		UUID[] workflowIds = new UUID[size];
		Long[] fencingTokens = new Long[size];

		for (int i = 0; i < size; i++) {
			LeaseKey lease = Objects.requireNonNull(activeLeases.get(i), "activeLeases must not contain null");
			workflowIds[i] = lease.workflowId();
			fencingTokens[i] = lease.fencingToken();
		}

		return jdbcClient.sql(SEND_BATCH_HEARTBEAT_SQL)
						 .param("leaseMillis", leaseDuration.toMillis())
						 .param("workflowIds", workflowIds, Types.ARRAY)
						 .param("fencingTokens", fencingTokens, Types.ARRAY)
						 .query((rs, rowNum) -> new LeaseKey(
								 rs.getObject("id", UUID.class),
								 rs.getLong("fencing_token")
						 ))
						 .list();
	}

	

	/*
	helper methods
	 */
	private static WorkflowInstanceRecord mapRow(ResultSet rs, int rowNum) throws SQLException
	{
		return new WorkflowInstanceRecord(
				rs.getObject("id", UUID.class),
				rs.getString("workflow_name"),
				rs.getString("workflow_version"),
				WorkflowStatus.valueOf(rs.getString("status")),
				rs.getString("current_step"),
				rs.getString("input_payload"),
				rs.getString("shared_context"),
				rs.getString("output_payload"),
				rs.getString("last_error"),
				rs.getString("locked_by"),
				toInstant(rs, "locked_at"),
				toInstant(rs, "locked_until"),
				toInstant(rs, "last_heartbeat_at"),
				rs.getLong("fencing_token"),
				rs.getInt("attempt_count"),
				toInstant(rs, "scheduled_at"),
				toInstant(rs, "completed_at"),
				toInstant(rs, "created_at"),
				toInstant(rs, "updated_at")
		);
	}

	private static void requireNonBlank(String value, String fieldName)
	{
		if(value == null || value.isBlank()) {
			throw new IllegalArgumentException(fieldName + " must not be blank");
		}
	}

	private static void validateLeaseDuration(Duration leaseDuration)
	{
		Objects.requireNonNull(leaseDuration, "leaseDuration must not be null");
		if(leaseDuration.isNegative() || leaseDuration.isZero()) {
			throw new IllegalArgumentException("leaseDuration must be positive");
		}
	}

	private static Instant toInstant(ResultSet rs, String column) throws SQLException
	{
		OffsetDateTime odt = rs.getObject(column, OffsetDateTime.class);
		return odt != null ? odt.toInstant() : null;
	}
}
