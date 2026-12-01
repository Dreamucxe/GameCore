package com.gamecore.actions.data

import com.gamecore.actions.model.ActionProfile
import com.gamecore.actions.model.ActionSequence
import com.gamecore.actions.model.ActionTrigger
import com.gamecore.core.common.IoDispatcher
import com.gamecore.data.database.ActionsDao
import com.gamecore.data.database.ActionsMappers
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The list-row projection of a saved sequence.
 *
 * The point list and the document stay on disk until a sequence is actually opened: a library screen
 * needs a name, a duration and a count, not two hundred thousand samples per row. [pointCount] and
 * [durationUs] are the denormalised columns the DAO reads, so listing is one query with no JSON parse.
 */
data class ActionSequenceSummary(
    val id: Long,
    val profileId: Long?,
    val name: String,
    val packageName: String?,
    val pointCount: Int,
    val durationUs: Long,
    val createdAt: Long,
    val updatedAt: Long,
)

/**
 * The only path to the Actions tables.
 *
 * Every write validates what it can before touching Room, every database failure becomes a failed
 * [Result] with a short sentence (never an exception message that could quote a row), and a sequence's
 * document is encoded and decoded only through [ActionSequenceCodec]. A row whose document this build
 * cannot read is treated as absent by [sequence] rather than as a crash: one unreadable recording must
 * not take down the library around it.
 *
 * Observed lists are `Flow` and come straight from the DAO; all one-shot reads and every write run on
 * the injected IO dispatcher, so no caller can accidentally put a SQLCipher query on the main thread.
 */
@Singleton
class ActionsRepository @Inject constructor(
    private val dao: ActionsDao,
    @IoDispatcher private val io: CoroutineDispatcher,
) {

    val profiles: Flow<List<ActionProfile>> =
        dao.observeProfiles().map { rows -> rows.map { ActionsMappers.toModel(it) } }

    fun sequences(profileId: Long?): Flow<List<ActionSequenceSummary>> =
        dao.observeSequences(profileId).map { rows -> rows.map { ActionsMappers.toSummary(it) } }

    suspend fun profile(id: Long): ActionProfile? = withContext(io) {
        dao.profile(id)?.let { ActionsMappers.toModel(it) }
    }

    suspend fun profileFor(packageName: String): ActionProfile? = withContext(io) {
        dao.profileFor(packageName)?.let { ActionsMappers.toModel(it) }
    }

    /**
     * The profile for [packageName], created on first use.
     *
     * The read-then-insert has a race two callers can lose at once; the unique index on `package_name`
     * is what settles it. A failed insert is followed by a re-read, and only the profile the winner wrote
     * is returned. If the re-read finds nothing the insert failed for a real reason (a full disk, a
     * closed database), so the original failure is rethrown rather than a phantom profile being handed
     * back with id zero.
     */
    suspend fun ensureProfile(packageName: String, name: String): ActionProfile = withContext(io) {
        dao.profileFor(packageName)?.let { return@withContext ActionsMappers.toModel(it) }
        val now = System.currentTimeMillis()
        val candidate = ActionProfile(
            packageName = packageName,
            name = name,
            createdAt = now,
            updatedAt = now,
        )
        val id = try {
            dao.insertProfile(ActionsMappers.toEntity(candidate))
        } catch (error: Exception) {
            dao.profileFor(packageName)?.let { return@withContext ActionsMappers.toModel(it) }
            throw error
        }
        candidate.copy(id = id)
    }

    /** Inserts when [profile] has no id, updates otherwise; both timestamps are set here. */
    suspend fun saveProfile(profile: ActionProfile): Result<Long> = withContext(io) {
        try {
            val now = System.currentTimeMillis()
            val stamped = profile.copy(
                createdAt = if (profile.createdAt > 0L) profile.createdAt else now,
                updatedAt = now,
            )
            val id = if (stamped.id == 0L) {
                dao.insertProfile(ActionsMappers.toEntity(stamped))
            } else {
                dao.updateProfile(ActionsMappers.toEntity(stamped))
                stamped.id
            }
            Result.success(id)
        } catch (error: Exception) {
            Result.failure(failure("The profile could not be saved.", error))
        }
    }

    /** Deletes the profile, its sequences and its triggers in one transaction. */
    suspend fun deleteProfile(id: Long): Result<Unit> {
        if (id <= 0L) return Result.failure(IllegalArgumentException("That profile has no id."))
        return withContext(io) {
            try {
                dao.deleteProfileCascade(id)
                Result.success(Unit)
            } catch (error: Exception) {
                Result.failure(failure("The profile could not be deleted.", error))
            }
        }
    }

    /**
     * One full sequence, or null when the row is gone or its document cannot be read by this build.
     *
     * A decode failure is deliberately indistinguishable from absence here: the library shows a sequence
     * only if it can be played, and a row written by a newer format should disappear from an older build
     * rather than throw every time the list refreshes.
     */
    suspend fun sequence(id: Long): ActionSequence? = withContext(io) {
        val row = dao.sequence(id) ?: return@withContext null
        val decoded = ActionSequenceCodec.decode(row.document).getOrNull() ?: return@withContext null
        ActionsMappers.toModel(row, decoded)
    }

    /**
     * Encodes and writes a sequence.
     *
     * The point cap is checked before encoding so an oversized recording never becomes an oversized
     * string. On update the row's original creation time is kept when the caller passes zero, because a
     * model that came from the editor has no reason to carry it and a save should not rewrite history.
     */
    suspend fun saveSequence(sequence: ActionSequence): Result<Long> {
        if (sequence.points.size > ActionSequenceCodec.MAX_POINTS) {
            return Result.failure(IllegalArgumentException("The sequence has too many points."))
        }
        return withContext(io) {
            try {
                val now = System.currentTimeMillis()
                val existing = if (sequence.id != 0L) dao.sequence(sequence.id) else null
                val stamped = sequence.copy(
                    createdAt = when {
                        sequence.createdAt > 0L -> sequence.createdAt
                        existing != null -> existing.createdAt
                        else -> now
                    },
                    updatedAt = now,
                )
                val document = ActionSequenceCodec.encode(stamped)
                val entity = ActionsMappers.toEntity(stamped, document)
                val id = if (stamped.id == 0L) {
                    dao.insertSequence(entity)
                } else {
                    dao.updateSequence(entity)
                    stamped.id
                }
                Result.success(id)
            } catch (error: Exception) {
                Result.failure(failure("The sequence could not be saved.", error))
            }
        }
    }

    suspend fun deleteSequence(id: Long): Result<Unit> {
        if (id <= 0L) return Result.failure(IllegalArgumentException("That sequence has no id."))
        return withContext(io) {
            try {
                dao.deleteSequence(id)
                Result.success(Unit)
            } catch (error: Exception) {
                Result.failure(failure("The sequence could not be deleted.", error))
            }
        }
    }

    fun triggers(profileId: Long): Flow<List<ActionTrigger>> =
        dao.observeTriggers(profileId).map { rows -> rows.mapNotNull { ActionsMappers.toModel(it) } }

    /**
     * Replaces a profile's trigger set.
     *
     * Slots outside `0 until ActionTrigger.MAX_SLOTS` are dropped rather than clamped, so a corrupted or
     * future-version row cannot silently become slot 9. Duplicate slots collapse to the last value the
     * caller supplied, and every id is zeroed: the caller is saving a set, not editing individual rows,
     * and the old rows are about to be deleted. The delete and insert are one DAO transaction.
     */
    suspend fun saveTriggers(profileId: Long, triggers: List<ActionTrigger>): Result<Unit> {
        if (profileId <= 0L) {
            return Result.failure(IllegalArgumentException("That profile has no id."))
        }
        return withContext(io) {
            try {
                val rows = triggers
                    .filter { it.slot in 0 until ActionTrigger.MAX_SLOTS }
                    .associateBy { it.slot }
                    .values
                    .sortedBy { it.slot }
                    .map { ActionsMappers.toEntity(it.copy(id = 0L, profileId = profileId)) }
                dao.replaceTriggers(profileId, rows)
                Result.success(Unit)
            } catch (error: Exception) {
                Result.failure(failure("The triggers could not be saved.", error))
            }
        }
    }

    /** Decodes a file without writing anything; the caller decides which profile it belongs to. */
    suspend fun importSequence(json: String): Result<ActionSequence> = withContext(io) {
        try {
            ActionSequenceCodec.decode(json)
        } catch (error: Exception) {
            Result.failure(failure("The sequence file could not be read.", error))
        }
    }

    fun exportSequence(sequence: ActionSequence): String = ActionSequenceCodec.encode(sequence)

    /** A short failure that names the operation and the exception type, never a row or SQL fragment. */
    private fun failure(message: String, error: Throwable): IllegalArgumentException =
        IllegalArgumentException("$message (${error.javaClass.simpleName})")
}
