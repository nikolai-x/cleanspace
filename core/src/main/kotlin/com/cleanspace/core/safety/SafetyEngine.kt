package com.cleanspace.core.safety

import com.cleanspace.core.model.Decision
import com.cleanspace.core.model.DecisionState
import com.cleanspace.core.model.ItemGroup
import com.cleanspace.core.model.MediaItem
import com.cleanspace.core.ports.FileVerification

data class SkippedActionItem(
    val itemId: String,
    val displayName: String,
    val reason: String
)

data class VerifiedActionPlan(
    val approvedToTrash: List<MediaItem>,
    val skipped: List<SkippedActionItem>
)

/**
 * Enforces the 4 non-negotiable CleanSpace safety rules in `:core`.
 * No setting, card, or future feature may bypass these checks.
 */
object SafetyEngine {

    /**
     * Safety Rule 4: Favorites and protected items (and already trashed items) are NEVER suggested.
     */
    fun isEligibleForSuggestion(
        item: MediaItem,
        decision: Decision?
    ): Boolean {
        if (item.isFavorite) return false
        if (item.isTrashed) return false
        if (decision != null && decision.state == DecisionState.PROTECTED) return false
        if (decision != null && decision.state == DecisionState.KEEP) {
            // Remembered Keep stays Keep unless the file changed since decision
            val unchanged = decision.sizeBytesAtDecision == item.sizeBytes &&
                decision.modifiedMillisAtDecision == item.dateModifiedMillis
            if (unchanged) return false
        }
        return true
    }

    /**
     * Fail-closed rule: items whose analysis failed may never be pre-selected.
     */
    fun allowPreSelection(item: MediaItem, decision: Decision?): Boolean {
        if (item.analysisFailed) return false
        return isEligibleForSuggestion(item, decision)
    }

    /**
     * Safety Rule 2: Never delete the last copy.
     * Every duplicate group and every set must keep at least 1 item.
     * Confirm button in Set View MUST be disabled whenever this returns false.
     */
    fun canConfirmSet(
        group: ItemGroup,
        removedItemIds: Set<String>
    ): Boolean {
        val memberIds = group.members.map { it.itemId }.toSet()
        if (memberIds.isEmpty()) return false
        val remainingKept = memberIds - removedItemIds
        return remainingKept.isNotEmpty()
    }

    /**
     * Safety Rule 2 enforcement for any batch of selected removals:
     * Ensures no group loses its last copy even if a caller passes all group members.
     */
    fun enforceKeepAtLeastOnePerGroup(
        requestedRemovals: List<MediaItem>,
        groups: List<ItemGroup>
    ): Pair<List<MediaItem>, List<SkippedActionItem>> {
        val requestedIds = requestedRemovals.map { it.id }.toMutableSet()
        val blocked = mutableListOf<SkippedActionItem>()
        val itemsById = requestedRemovals.associateBy { it.id }

        for (group in groups) {
            val memberIds = group.members.map { it.itemId }
            if (memberIds.isEmpty()) continue
            val remaining = memberIds.filter { it !in requestedIds }
            if (remaining.isEmpty()) {
                // Rescue the highest-ranked (suggestedKeep) member so the group always keeps >= 1 copy
                val rescuedId = group.members.firstOrNull { it.suggestedKeep }?.itemId
                    ?: group.members.minByOrNull { it.rank }?.itemId
                    ?: memberIds.first()
                requestedIds.remove(rescuedId)
                val rescuedItem = itemsById[rescuedId]
                blocked += SkippedActionItem(
                    itemId = rescuedId,
                    displayName = rescuedItem?.displayName ?: rescuedId,
                    reason = "Protected by safety rule: cannot delete the last copy in ${group.title}"
                )
            }
        }

        val allowed = requestedRemovals.filter { it.id in requestedIds }
        return allowed to blocked
    }

    /**
     * Safety Rule 3: Re-check right before acting.
     * - Item must not be favorite or protected (Rule 4 re-verified).
     * - Item must still exist, be readable, and have the exact same size & modified date since review.
     * - If item belongs to a group (duplicate/similar/takes), at least one kept item in its group
     *   must still exist and be readable.
     */
    fun verifyBeforeTrash(
        requestedRemovals: List<MediaItem>,
        decisions: Map<String, Decision>,
        groups: List<ItemGroup>,
        verifications: Map<String, FileVerification>
    ): VerifiedActionPlan {
        val skipped = mutableListOf<SkippedActionItem>()

        // First enforce Rule 2 (never delete last copy in any group)
        val (rule2Allowed, rule2Blocked) = enforceKeepAtLeastOnePerGroup(requestedRemovals, groups)
        skipped += rule2Blocked

        val allowedIds = rule2Allowed.map { it.id }.toSet()
        val groupsByMember = mutableMapOf<String, MutableList<ItemGroup>>()
        for (g in groups) {
            for (m in g.members) {
                groupsByMember.getOrPut(m.itemId) { mutableListOf() }.add(g)
            }
        }

        val approved = mutableListOf<MediaItem>()

        for (item in rule2Allowed) {
            val decision = decisions[item.id]
            // Re-verify Rule 4
            if (item.isFavorite || decision?.state == DecisionState.PROTECTED) {
                skipped += SkippedActionItem(item.id, item.displayName, "Favorite or protected item")
                continue
            }

            // Re-verify Rule 3a: item unchanged since review
            val verification = verifications[item.id]
            if (verification == null || !verification.existsAndReadable) {
                skipped += SkippedActionItem(item.id, item.displayName, "File no longer exists or cannot be read")
                continue
            }
            if (verification.currentSizeBytes != item.sizeBytes ||
                verification.currentModifiedMillis != item.dateModifiedMillis
            ) {
                skipped += SkippedActionItem(item.id, item.displayName, "File changed since review")
                continue
            }

            // Re-verify Rule 3b: kept mate in any group still exists & opens
            val memberGroups = groupsByMember[item.id].orEmpty()
            var keptMateHealthy = true
            for (group in memberGroups) {
                val keptMates = group.members.map { it.itemId }.filter { it !in allowedIds }
                val anyHealthy = keptMates.any { mateId ->
                    verifications[mateId]?.existsAndReadable == true
                }
                if (!anyHealthy) {
                    keptMateHealthy = false
                    break
                }
            }
            if (!keptMateHealthy) {
                skipped += SkippedActionItem(
                    item.id,
                    item.displayName,
                    "Kept copy in group could not be verified on disk"
                )
                continue
            }

            approved += item
        }

        return VerifiedActionPlan(approvedToTrash = approved, skipped = skipped)
    }
}
