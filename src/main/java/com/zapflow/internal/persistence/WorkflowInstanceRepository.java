package com.zapflow.internal.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import com.zapflow.api.WorkflowStatus;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;

import static com.zapflow.internal.persistence.WorkflowDatabaseQueries.CLAIM_NEXT_SQL;
import static com.zapflow.internal.persistence.WorkflowDatabaseQueries.RENEW_LEASE_SQL;

/**
 * Single persistence boundary for all SQL operations against {@code workflow_instances}.
 */
public class WorkflowInstanceRepository
{

	private static final RowMapper<WorkflowInstanceRecord> ROW_MAPPER = WorkflowInstanceRepository::mapRow;

	private final JdbcClient jdbcClient;

	public WorkflowInstanceRepository(JdbcClient jdbcClient)
	{
		this.jdbcClient = Objects.requireNonNull(jdbcClient, "jdbcClient must not be null");
	}

	/**
	 * Atomically claims up to {@code batchSize} workflow instances that are either
	 * {@code PENDING} (with {@code next_retry_at <= NOW()}) or {@code RUNNING} with an
	 * expired lease ({@code locked_until < NOW()}), filtered to {@code workflowNames}.
	 *
	 * @param workerId      unique identifier of the claiming worker/pod
	 * @param leaseDuration lease duration applied to {@code locked_until}
	 * @param batchSize     maximum number of instances to claim
	 * @param workflowNames registered workflow names eligible to be claimed by this worker
	 *
	 * @return the claimed and newly fenced workflow instance records
	 */
	public List<WorkflowInstanceRecord> claimNext(
			String workerId,
			Duration leaseDuration,
			int batchSize,
			Collection<String> workflowNames
	)
	{
		if(workerId == null || workerId.isBlank()) {
			throw new IllegalArgumentException("workerId must not be blank");
		}
		validateLeaseDuration(leaseDuration);
		if(batchSize <= 0) {
			throw new IllegalArgumentException("batchSize must be positive");
		}
		if(workflowNames == null || workflowNames.isEmpty()) {
			return List.of();
		}

		return jdbcClient.sql(CLAIM_NEXT_SQL)
						 .param("workerId", workerId)
						 .param("leaseMillis", leaseDuration.toMillis())
						 .param("batchSize", batchSize)
						 .param("workflowNames", workflowNames)
						 .query(ROW_MAPPER)
						 .list();
	}

	/**
	 * Sends a heartbeat for a single running workflow instance by extending its lease
	 * ({@code locked_until}) if and only if it is still {@code RUNNING} and matches the
	 * expected {@code fencingToken}.
	 *
	 * @param id            workflow instance ID
	 * @param fencingToken  expected fencing token for the active claim
	 * @param leaseDuration new lease duration from {@code NOW()}
	 *
	 * @return the updated {@code locked_until} timestamp, or empty if the lease was lost
	 * (e.g. reclaimed by another worker, completed, or cancelled)
	 */
	public Optional<Instant> renewLease(UUID id, long fencingToken, Duration leaseDuration)
	{
		Objects.requireNonNull(id, "id must not be null");
		validateLeaseDuration(leaseDuration);

		if(fencingToken < 0) {
			throw new IllegalArgumentException("fencingToken must not be negative");
		}

		return jdbcClient.sql(RENEW_LEASE_SQL)
						 .param("id", id)
						 .param("fencingToken", fencingToken)
						 .param("leaseMillis", leaseDuration.toMillis())
						 .query((rs, rowNum) -> toInstant(rs, "locked_until"))
						 .optional();
	}

	private static WorkflowInstanceRecord mapRow(ResultSet rs, int rowNum) throws SQLException
	{
		return new WorkflowInstanceRecord(
				rs.getObject("id", UUID.class),
				rs.getString("workflow_name"),
				rs.getInt("workflow_version"),
				WorkflowStatus.valueOf(rs.getString("status")),
				rs.getString("current_step"),
				rs.getString("input_payload"),
				rs.getString("shared_context"),
				rs.getString("output_payload"),
				rs.getString("last_error"),
				rs.getString("locked_by"),
				toInstant(rs, "locked_until"),
				rs.getLong("fencing_token"),
				rs.getInt("attempt_count"),
				toInstant(rs, "next_retry_at"),
				toInstant(rs, "completed_at"),
				toInstant(rs, "locked_at"),
				toInstant(rs, "created_at"),
				toInstant(rs, "updated_at")
		);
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
