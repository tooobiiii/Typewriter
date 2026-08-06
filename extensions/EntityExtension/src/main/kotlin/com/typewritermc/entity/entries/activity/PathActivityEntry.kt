package com.typewritermc.entity.entries.activity

import com.typewritermc.core.books.pages.Colors
import com.typewritermc.core.entries.Ref
import com.typewritermc.core.entries.emptyRef
import com.typewritermc.core.extension.annotations.Entry
import com.typewritermc.core.extension.annotations.Help
import com.typewritermc.engine.paper.entry.entity.*
import com.typewritermc.engine.paper.entry.entries.EntityActivityEntry
import com.typewritermc.engine.paper.entry.entries.GenericEntityActivityEntry
import com.typewritermc.engine.paper.utils.firstWalkableLocationBelow
import com.typewritermc.roadnetwork.*
import com.typewritermc.roadnetwork.gps.PointToPointGPS

@Entry("path_activity", "Moving along a predefined path", Colors.BLUE, "material-symbols:conversion-path")
/**
 * The `Path Activity` is an activity that moves along a predefined path.
 * The entity will move to each location in the set in order.
 * Once the entity reaches the last location, it will do the idle activity.
 *
 * ## How could this be used?
 * This could be used to have a tour guide that moves along the post-important paths.
 */
class PathActivityEntry(
    override val id: String = "",
    override val name: String = "",
    override val roadNetwork: Ref<RoadNetworkEntry> = emptyRef(),
    override val nodes: List<RoadNodeId> = emptyList(),
    @Help("The activity that will be used when the entity is at the final location.")
    val idleActivity: Ref<out EntityActivityEntry> = emptyRef(),
) : GenericEntityActivityEntry, RoadNodeCollectionEntry {
    override fun create(context: ActivityContext, currentLocation: PositionProperty): EntityActivity<ActivityContext> {
        if (nodes.isEmpty()) return IdleActivity.create(context, currentLocation)
        return PathActivity(roadNetwork, nodes, currentLocation, idleActivity)
    }
}

private class PathActivity(
    override val roadNetwork: Ref<RoadNetworkEntry>,
    private val nodes: List<RoadNodeId>,
    startLocation: PositionProperty,
    private val idleActivity: Ref<out EntityActivityEntry>,
) : RouteActivity(startLocation) {
    private var currentLocationIndex = 0

    override fun refreshActivity(context: ActivityContext, network: RoadNetwork): TickResult {
        if (nodes.size <= currentLocationIndex) {
            replaceActivity(
                context,
                idleActivity.get()?.create(context, currentPosition) ?: IdleActivity(currentPosition)
            )
            return TickResult.CONSUMED
        }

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
        currentLocationIndex = (currentLocationIndex + 1)
        refreshActivity(context, network)
        // If we refreshed to nothing, we are done.
        if (activity is IdleActivity) {
            return TickResult.IGNORED
        }

        return TickResult.CONSUMED
    }
}