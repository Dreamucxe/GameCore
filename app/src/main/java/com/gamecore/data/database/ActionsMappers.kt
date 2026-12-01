package com.gamecore.data.database

import com.gamecore.actions.data.ActionSequenceSummary
import com.gamecore.actions.model.ActionProfile
import com.gamecore.actions.model.ActionSequence
import com.gamecore.actions.model.ActionTrigger
import com.gamecore.actions.model.VolumeAction

/**
 * Room rows ↔ Actions-domain models.
 *
 * Enum columns are names, not ordinals, and an unrecognised name is degraded rather than thrown: a
 * `VolumeAction` this build does not know becomes [VolumeAction.NONE] because a key that does nothing is
 * the safe direction, while a trigger row with a slot outside `0 until ActionTrigger.MAX_SLOTS` is
 * dropped by returning null and the repository's `mapNotNull`. A row written by a newer build must never
 * crash the list, and it must never render an eleventh floating button.
 *
 * Sequence documents are not decoded here. [toModel] takes the already-decoded model and copies the row's
 * identity and timestamps onto it, so the one decoder stays [com.gamecore.actions.data.ActionSequenceCodec]
 * and a row whose document is unreadable can be skipped by the repository instead of failing a whole list.
 */
object ActionsMappers {

    // ------------------------------------------------------------------------------------ profiles

    fun toEntity(profile: ActionProfile): ActionProfileEntity = ActionProfileEntity(
        id = profile.id,
        packageName = profile.packageName,
        name = profile.name,
        volumeUp = profile.volumeUp.name,
        volumeDown = profile.volumeDown.name,
        volumeUpSequenceId = profile.volumeUpSequenceId,
        volumeDownSequenceId = profile.volumeDownSequenceId,
        createdAt = profile.createdAt,
        updatedAt = profile.updatedAt,
    )

    fun toModel(entity: ActionProfileEntity): ActionProfile = ActionProfile(
        id = entity.id,
        packageName = entity.packageName,
        name = entity.name,
        volumeUp = volumeAction(entity.volumeUp),
        volumeDown = volumeAction(entity.volumeDown),
        volumeUpSequenceId = entity.volumeUpSequenceId,
        volumeDownSequenceId = entity.volumeDownSequenceId,
        createdAt = entity.createdAt,
        updatedAt = entity.updatedAt,
    )

    private fun volumeAction(name: String): VolumeAction =
        VolumeAction.entries.firstOrNull { it.name == name } ?: VolumeAction.NONE

    // ----------------------------------------------------------------------------------- sequences

    /**
     * The metadata columns of a sequence row.
     *
     * [document] is supplied by the caller, which is the repository, because encoding is the codec's job
     * and not this mapper's. The point count comes from the model's own list and the duration from the
     * model as recorded, so the summary columns describe what the caller asked to save rather than a
     * second, possibly different, reading of the document.
     */
    fun toEntity(sequence: ActionSequence, document: String): ActionSequenceEntity =
        ActionSequenceEntity(
            id = sequence.id,
            profileId = sequence.profileId,
            name = sequence.name,
            packageName = sequence.packageName,
            document = document,
            pointCount = sequence.points.size,
            durationUs = sequence.durationUs,
            screenWidth = sequence.screenWidth,
            screenHeight = sequence.screenHeight,
            rotation = sequence.rotation,
            createdAt = sequence.createdAt,
            updatedAt = sequence.updatedAt,
        )

    fun toSummary(entity: ActionSequenceEntity): ActionSequenceSummary = ActionSequenceSummary(
        id = entity.id,
        profileId = entity.profileId,
        name = entity.name,
        packageName = entity.packageName,
        pointCount = entity.pointCount,
        durationUs = entity.durationUs,
        createdAt = entity.createdAt,
        updatedAt = entity.updatedAt,
    )

    /**
     * Combines a row's identity with its decoded document.
     *
     * The document is the source of truth for everything a recording carries, but the row owns the id,
     * the profile it belongs to and both timestamps — those are database facts the file format does not
     * carry. A document with a blank name or no package falls back to the row's column, which is the only
     * case where the two can disagree without one of them being wrong.
     */
    fun toModel(entity: ActionSequenceEntity, decoded: ActionSequence): ActionSequence = decoded.copy(
        id = entity.id,
        profileId = entity.profileId,
        name = decoded.name.ifBlank { entity.name },
        packageName = decoded.packageName ?: entity.packageName,
        createdAt = entity.createdAt,
        updatedAt = entity.updatedAt,
    )

    // ------------------------------------------------------------------------------------ triggers

    fun toEntity(trigger: ActionTrigger): ActionTriggerEntity = ActionTriggerEntity(
        id = trigger.id,
        profileId = trigger.profileId,
        slot = trigger.slot,
        sequenceId = trigger.sequenceId,
        label = trigger.label,
        xFraction = trigger.xFraction,
        yFraction = trigger.yFraction,
        sizeDp = trigger.sizeDp,
        opacityPercent = trigger.opacityPercent,
        visible = trigger.visible,
    )

    /** Null for a slot this build cannot place, so the caller drops the row rather than clamping it. */
    fun toModel(entity: ActionTriggerEntity): ActionTrigger? {
        if (entity.slot !in 0 until ActionTrigger.MAX_SLOTS) return null
        return ActionTrigger(
            id = entity.id,
            profileId = entity.profileId,
            slot = entity.slot,
            sequenceId = entity.sequenceId,
            label = entity.label,
            xFraction = entity.xFraction,
            yFraction = entity.yFraction,
            sizeDp = entity.sizeDp,
            opacityPercent = entity.opacityPercent,
            visible = entity.visible,
        )
    }
}
