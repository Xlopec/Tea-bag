package io.github.xlopec.tea.time.travel.plugin.model

import androidx.compose.runtime.Immutable
import io.github.xlopec.tea.time.travel.plugin.util.map
import io.github.xlopec.tea.time.travel.protocol.ComponentId
import kotlinx.collections.immutable.PersistentList
import kotlinx.collections.immutable.persistentListOf

/**
 * Represents state of a component under debug.
 *
 * Invariants:
 * * `filteredSnapshots.size <= snapshots.size`
 * * `filteredSnapshots.ids in snapshots.ids`
 *
 * @property previewing the snapshot the component shows while previewing, null while it shows its live timeline
 */
@Immutable
data class DebuggableComponent(
    val id: ComponentId,
    val state: Value,
    val filter: Filter = Filter.empty(),
    val snapshots: PersistentList<OriginalSnapshot> = persistentListOf(),
    val filteredSnapshots: PersistentList<FilteredSnapshot> = persistentListOf(),
    val previewing: SnapshotId? = null,
) {
    /**
     * Creates a DebuggableComponent with reset state
     */
    constructor(
        id: ComponentId,
        state: Value,
        snapshots: PersistentList<OriginalSnapshot>,
    ) : this(id, state, Filter.empty(), snapshots, snapshots.map(OriginalSnapshot::toFiltered))

    init {
        require(filteredSnapshots.size <= snapshots.size) {
            """
            filteredSnapshots.size > snapshots.size,
            snapshots=$snapshots",
            filtered=$filteredSnapshots
            """.trimIndent()
        }
    }
}

fun DebuggableComponent.updateFilter(
    filterInput: String,
    ignoreCase: Boolean,
    option: FilterOption
): DebuggableComponent = updateFilter(Filter.new(filterInput, option, ignoreCase))

fun DebuggableComponent.updateFilter(
    filter: Filter
): DebuggableComponent {
    val filtered = filter.predicate.value.fold({ filteredSnapshots }, { snapshots.filteredBy(it) })
    return copy(filter = filter, filteredSnapshots = filtered)
}

fun DebuggableComponent.appendSnapshot(
    snapshot: OriginalSnapshot,
    state: Value
): DebuggableComponent {
    val filtered = filter.predicate.value.fold({ snapshot.toFiltered() }, { snapshot.filteredBy(it) })
    return copy(
        snapshots = snapshots.add(snapshot),
        filteredSnapshots = filtered?.let(filteredSnapshots::add) ?: filteredSnapshots,
        state = state
    )
}

fun DebuggableComponent.dropExtraSnapshots(
    maxSnapshots: UInt
): DebuggableComponent {
    var filteredSnapshots = filteredSnapshots
    var snapshots = snapshots

    while (snapshots.size.toUInt() > maxSnapshots) {
        val temp = snapshots.first()
        snapshots = snapshots.removeAt(0)
        // Works only when filtered snapshots preserve original snapshots ordering
        if (temp.meta == filteredSnapshots.firstOrNull()?.meta) {
            filteredSnapshots = filteredSnapshots.removeAt(0)
        }
    }

    return takeIf { it.snapshots === snapshots && it.filteredSnapshots === filteredSnapshots }
        ?: copy(snapshots = snapshots, filteredSnapshots = filteredSnapshots)
}

fun DebuggableComponent.removeSnapshots(
    ids: Set<SnapshotId>
): DebuggableComponent =
    copy(
        snapshots = snapshots.removeAll { s -> s.meta.id in ids },
        filteredSnapshots = filteredSnapshots.removeAll { s -> s.meta.id in ids }
    )

// the component continues from the snapshot, the ones after it are gone and nothing is previewed anymore
internal fun DebuggableComponent.restartFrom(
    id: SnapshotId,
): DebuggableComponent {
    val index = snapshots.indexOfFirst { snapshot -> snapshot.meta.id == id }

    if (index < 0) return this

    val dropped = snapshots.drop(index + 1).mapTo(HashSet()) { snapshot -> snapshot.meta.id }

    return removeSnapshots(dropped).copy(state = snapshots[index].state, previewing = null)
}

fun DebuggableComponent.removeSnapshots(): DebuggableComponent =
    copy(
        snapshots = persistentListOf(),
        filteredSnapshots = persistentListOf()
    )
