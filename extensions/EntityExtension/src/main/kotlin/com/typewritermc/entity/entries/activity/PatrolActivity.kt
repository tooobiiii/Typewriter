package com.typewritermc.entity.entries.activity

import com.typewritermc.core.books.pages.Colors
import com.typewritermc.core.entries.Ref
import com.typewritermc.core.entries.emptyRef
import com.typewritermc.core.extension.annotations.Entry
import com.typewritermc.engine.paper.entry.entity.*
import com.typewritermc.engine.paper.entry.entries.GenericEntityActivityEntry
import com.typewritermc.engine.paper.utils.firstWalkableLocationBelow
import com.typewritermc.roadnetwork.*
import com.typewritermc.roadnetwork.gps.PointToPointGPS


@Entry("patrol_activity", "Moving around a set of locations", Colors.BLUE, "fa6-solid:route")
/**
 * The `PatrolActivity` is an activity that makes the entity move around a set of locations.
 * The entity will move to each location in the set in order.
 * Once the entity reaches the last location, it will start back at the first location.
 *
 * ## How could this be used?
 * This could be used to make guards patrol around a set of locations.
 */
class PatrolActivityEntry(
    override val id: String = "",
    override val name: String = "",
    override val roadNetwork: Ref<RoadNetworkEntry> = emptyRef(),
    override val nodes: List<RoadNodeId> = emptyList(),
) : GenericEntityActivityEntry, RoadNodeCollectionEntry {
    override fun create(
        context: ActivityContext,
        currentLocation: PositionProperty
    ): EntityActivity<ActivityContext> {
        if (nodes.isEmpty()) return IdleActivity.create(context, currentLocation)
        return PatrolActivity(roadNetwork, nodes, currentLocation) { nodes, index ->
            (index + 1) % nodes.size
        }
    }
}

class PatrolActivity(
    override val roadNetwork: Ref<RoadNetworkEntry>,
    private val nodes: List<RoadNodeId>,
    startLocation: PositionProperty,
    private val nextNodeIndexFetcher: (List<RoadNodeId>, Int) -> Int,
) : RouteActivity(startLocation) {
    private var currentLocationIndex = 0

    override fun refreshActivity(context: ActivityContext, network: RoadNetwork): TickResult {
        val targetNodeId = nodes.getOrNull(currentLocationIndex)
            ?: return TickResult.CONSUMED
        val targetNode = network.nodes.find { it.id == targetNodeId }
            ?: return TickResult.CONSUMED

        replaceActivity(
            context, NavigationActivity(
                PointToPointGPS(
                    roadNetwork,
                    {
                        val position = currentPosition.toPosition()
                        position.firstWalkableLocationBelow() ?: position
                    }) {
                    targetNode.position
                },
                currentPosition
            )
        )
        return TickResult.CONSUMED
    }

    override fun onChildCompleted(context: ActivityContext, network: RoadNetwork): TickResult {
        currentLocationIndex = nextNodeIndexFetcher(nodes, currentLocationIndex)
        refreshActivity(context, network)
        return TickResult.CONSUMED
    }
}
