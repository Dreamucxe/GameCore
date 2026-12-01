package com.gamecore.data.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/**
 * Reads and writes Actions profiles, recordings and floating triggers.
 *
 * Observed lists are `Flow`; one-shot reads and every write are `suspend`, matching the rest of the
 * database. Nothing here parses a sequence document — [ActionSequenceEntity.document] is opaque to the
 * DAO and is decoded only by the repository through the codec, so a malformed document costs one row in
 * the list rather than an exception out of a generated query method.
 *
 * The three tables carry no foreign keys. The two cascades a delete needs are written here as
 * `@Transaction` default methods ([deleteProfileCascade] and [replaceTriggers]), so the order is explicit
 * and a half-finished delete cannot leave triggers pointing at a profile that no longer exists.
 */
@Dao
interface ActionsDao {

    // ------------------------------------------------------------------------------------ profiles

    @Query("SELECT * FROM action_profiles ORDER BY name COLLATE NOCASE ASC")
    fun observeProfiles(): Flow<List<ActionProfileEntity>>

    @Query("SELECT * FROM action_profiles WHERE id = :id LIMIT 1")
    suspend fun profile(id: Long): ActionProfileEntity?

    @Query("SELECT * FROM action_profiles WHERE package_name = :packageName LIMIT 1")
    suspend fun profileFor(packageName: String): ActionProfileEntity?

    /** ABORT is deliberate: a second profile for one package is a caller bug, not a row to overwrite. */
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertProfile(profile: ActionProfileEntity): Long

    @Update
    suspend fun updateProfile(profile: ActionProfileEntity)

    @Query("DELETE FROM action_profiles WHERE id = :id")
    suspend fun deleteProfile(id: Long)

    // ----------------------------------------------------------------------------------- sequences

    /**
     * A profile's sequences, or every sequence when [profileId] is null.
     *
     * Room binds a nullable parameter as NULL, and `:profileId IS NULL` is the "all sequences" case the
     * library pane asks for. Most recent edit first, because the recording a user just made is the one
     * they are most likely to play next.
     */
    @Query(
        "SELECT * FROM action_sequences WHERE :profileId IS NULL OR profile_id = :profileId " +
            "ORDER BY updated_at DESC",
    )
    fun observeSequences(profileId: Long?): Flow<List<ActionSequenceEntity>>

    @Query("SELECT * FROM action_sequences ORDER BY updated_at DESC")
    fun observeAllSequences(): Flow<List<ActionSequenceEntity>>

    @Query("SELECT * FROM action_sequences WHERE id = :id LIMIT 1")
    suspend fun sequence(id: Long): ActionSequenceEntity?

    @Query("SELECT * FROM action_sequences WHERE profile_id = :profileId ORDER BY updated_at DESC")
    suspend fun allSequencesFor(profileId: Long): List<ActionSequenceEntity>

    @Query("SELECT COUNT(*) FROM action_sequences")
    suspend fun sequenceCount(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSequence(sequence: ActionSequenceEntity): Long

    @Update
    suspend fun updateSequence(sequence: ActionSequenceEntity)

    @Query("DELETE FROM action_sequences WHERE id = :id")
    suspend fun deleteSequence(id: Long)

    @Query("DELETE FROM action_sequences WHERE profile_id = :profileId")
    suspend fun deleteSequencesForProfile(profileId: Long)

    // ------------------------------------------------------------------------------------ triggers

    @Query("SELECT * FROM action_triggers WHERE profile_id = :profileId ORDER BY slot ASC")
    fun observeTriggers(profileId: Long): Flow<List<ActionTriggerEntity>>

    @Query("SELECT * FROM action_triggers WHERE profile_id = :profileId ORDER BY slot ASC")
    suspend fun triggers(profileId: Long): List<ActionTriggerEntity>

    /** REPLACE because a save rewrites the whole set and the caller has already zeroed every id. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTriggers(triggers: List<ActionTriggerEntity>)

    @Query("DELETE FROM action_triggers WHERE profile_id = :profileId")
    suspend fun deleteTriggersForProfile(profileId: Long)

    @Query("DELETE FROM action_triggers WHERE id = :id")
    suspend fun deleteTrigger(id: Long)

    /**
     * Replaces a profile's trigger set in one transaction.
     *
     * Delete-then-insert rather than a diff: the set is at most ten rows and the editor can move, add,
     * hide and rebind several of them in one save, so reconciling has no advantage over rewriting. The
     * unique `(profile_id, slot)` index would abort a partial insert anyway, which is why this must be
     * one transaction rather than two repository calls.
     */
    @Transaction
    suspend fun replaceTriggers(profileId: Long, triggers: List<ActionTriggerEntity>) {
        deleteTriggersForProfile(profileId)
        if (triggers.isNotEmpty()) upsertTriggers(triggers)
    }

    /**
     * Deletes a profile with its sequences and triggers.
     *
     * Order matters only for readability: triggers first, then sequences, then the profile itself, so a
     * reader of the log sees the dependants go before the row they name. No foreign key enforces it, and
     * that is fine — this method is the one delete path, and it is transactional.
     */
    @Transaction
    suspend fun deleteProfileCascade(id: Long) {
        deleteTriggersForProfile(id)
        deleteSequencesForProfile(id)
        deleteProfile(id)
    }
}
