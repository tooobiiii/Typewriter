package com.typewritermc.entity.entries.activity

import com.typewritermc.core.entries.Ref
import com.typewritermc.engine.paper.entry.entity.ActivityContext
import com.typewritermc.engine.paper.entry.entity.EntityActivity
import com.typewritermc.engine.paper.entry.entity.IdleActivity
import com.typewritermc.engine.paper.entry.entity.PositionProperty
import com.typewritermc.engine.paper.entry.entity.TickResult
import com.typewritermc.engine.paper.entry.entries.EntityProperty
import com.typewritermc.roadnetwork.RoadNetwork
import com.typewritermc.roadnetwork.RoadNetworkEntry
import com.typewritermc.roadnetwork.RoadNetworkManager
import org.koin.java.KoinJavaComponent

/**
 * Base for activities that walk routes over a road network.
 *
 * Owns the cached network and the child activity that does the moving. The network is fetched
 * lazily: until it is loaded the entity stands still, and every tick tries again.
 *
 * A resumed activity keeps whatever route it was walking, so only the first activation sets
 * anything up. Building the route again on every resume would discard the route cache in the GPS,
 * and a new search from between two nodes may not start where the walked route left off.
 */
abstract class RouteActivity(
    startPosition: PositionProperty,
) : EntityActivity<ActivityContext> {
    private var network: RoadNetwork? = null

    protected var activity: EntityActivity<in ActivityContext> = IdleActivity(startPosition)
        private set

    protected abstract val roadNetwork: Ref<RoadNetworkEntry>

    /** Build, or build again, whatever the activity should walk next. */
    protected abstract fun refreshActivity(context: ActivityContext, network: RoadNetwork): TickResult

    /** The child finished what it was walking; decide what comes next. */
    protected abstract fun onChildCompleted(context: ActivityContext, network: RoadNetwork): TickResult

    final override fun activate(context: ActivityContext, position: PositionProperty) {
        if (network != null) {
            resume(context, position)
            return
        }

        activity.dispose()
        activity = IdleActivity(position)
        setup(context)
    }

    /** Carry on from [position] where the activity was paused. */
    protected open fun resume(context: ActivityContext, position: PositionProperty) {
        activity.activate(context, position)
    }

    private fun setup(context: ActivityContext) {
        val network = KoinJavaComponent.get<RoadNetworkManager>(RoadNetworkManager::class.java)
            .getNetworkOrNull(roadNetwork) ?: return
        this.network = network
        refreshActivity(context, network)
    }

    final override fun tick(context: ActivityContext): TickResult {
        val network = network
        if (network == null) {
            setup(context)
            return TickResult.CONSUMED
        }

        return tickRoute(context, network)
    }

    protected open fun tickRoute(context: ActivityContext, network: RoadNetwork): TickResult {
        val result = activity.tick(context)
        if (result == TickResult.IGNORED) return onChildCompleted(context, network)
        return TickResult.CONSUMED
    }

    /** Swap in [next] as the walking child, tearing the old one down. */
    protected fun replaceActivity(
        context: ActivityContext,
        next: EntityActivity<in ActivityContext>,
        position: PositionProperty = currentPosition,
    ) {
        activity.deactivate(context)
        activity.dispose()
        activity = next
        next.activate(context, position)
    }

    override fun deactivate(context: ActivityContext) {
        activity.deactivate(context)
    }

    override fun dispose() {
        activity.dispose()
    }

    override val currentPosition: PositionProperty
        get() = activity.currentPosition

    override val currentProperties: List<EntityProperty>
        get() = activity.currentProperties
}
