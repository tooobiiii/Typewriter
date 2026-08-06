package com.typewritermc.entity.entries.activity

import com.typewritermc.core.entries.Ref
import com.typewritermc.core.entries.emptyRef
import com.typewritermc.core.utils.ok
import com.typewritermc.core.utils.point.Position
import com.typewritermc.core.utils.point.World
import com.typewritermc.engine.paper.entry.entity.ActivityContext
import com.typewritermc.engine.paper.entry.entity.EntityState
import com.typewritermc.engine.paper.entry.entity.TickResult
import com.typewritermc.engine.paper.entry.entity.toProperty
import com.typewritermc.engine.paper.entry.entries.EntityInstanceEntry
import com.typewritermc.roadnetwork.RoadNetworkEntry
import com.typewritermc.roadnetwork.gps.GPS
import com.typewritermc.roadnetwork.gps.GPSEdge
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import org.bukkit.entity.Player
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.core.qualifier.named
import org.koin.dsl.module

private val world = World("navigation-world")

private fun positionAt(x: Double) = Position(world, x, 64.0, 0.0, 0f, 0f)

private fun edgeBetween(start: Position, end: Position) = GPSEdge(start, end, weight = 1.0, length = 1.0)

private class NavigationContext : ActivityContext {
    override val instanceRef: Ref<out EntityInstanceEntry> = emptyRef()
    override val isViewed: Boolean = false
    override val viewers: List<Player> = emptyList()
    override val entityState: EntityState = EntityState()
}

private class RecordingGPS(private val edges: List<GPSEdge>) : GPS {
    override val roadNetwork: Ref<RoadNetworkEntry> = emptyRef()

    @Volatile
    var searches: Int = 0
        private set

    override suspend fun findPath(): Result<List<GPSEdge>> {
        searches++
        return ok(edges)
    }
}

// The route is searched on another thread, so ticking is how the test waits for it.
private fun NavigationActivity.tickUntil(context: ActivityContext, reached: () -> Boolean) {
    val deadline = System.currentTimeMillis() + 5_000
    while (!reached()) {
        if (System.currentTimeMillis() > deadline) throw AssertionError("The entity never got there")
        tick(context)
    }
}

class NavigationActivitySpec : FunSpec({
    val spawn = positionAt(0.0)
    val firstNode = positionAt(10.0)
    val secondNode = positionAt(20.0)

    // The dispatcher checks with Koin whether the plugin is still enabled before it dispatches.
    beforeSpec {
        startKoin {
            modules(module { factory<Boolean>(named("isEnabled")) { true } })
        }
    }

    afterSpec { stopKoin() }

    test("an entity that stopped between two nodes carries on to the one ahead of it") {
        val context = NavigationContext()
        val gps = RecordingGPS(listOf(edgeBetween(spawn, firstNode), edgeBetween(firstNode, secondNode)))
        val activity = NavigationActivity(gps, spawn.toProperty())

        activity.activate(context, spawn.toProperty())
        activity.tickUntil(context) { activity.currentPosition.x >= firstNode.x }

        activity.deactivate(context)
        activity.activate(context, activity.currentPosition)
        activity.tickUntil(context) { activity.currentPosition.x >= secondNode.x }

        gps.searches shouldBe 1
    }

    test("an entity displaced along the edge it was walking resumes without a new search") {
        val context = NavigationContext()
        val gps = RecordingGPS(listOf(edgeBetween(spawn, firstNode), edgeBetween(firstNode, secondNode)))
        val activity = NavigationActivity(gps, spawn.toProperty())

        activity.activate(context, spawn.toProperty())
        activity.tickUntil(context) { activity.currentPosition.x >= firstNode.x }
        // The finished edge is dropped on the next tick, so the second edge is the current one.
        activity.tick(context)

        activity.deactivate(context)
        activity.activate(context, positionAt(15.0).toProperty())
        activity.tickUntil(context) { activity.currentPosition.x >= secondNode.x }

        gps.searches shouldBe 1
    }

    test("an entity that was moved away while it was deactivated plans a new route") {
        val context = NavigationContext()
        val gps = RecordingGPS(listOf(edgeBetween(spawn, firstNode), edgeBetween(firstNode, secondNode)))
        val activity = NavigationActivity(gps, spawn.toProperty())

        activity.activate(context, spawn.toProperty())
        activity.tickUntil(context) { activity.currentPosition.x >= firstNode.x }

        activity.deactivate(context)
        activity.activate(context, positionAt(60.0).toProperty())

        activity.tickUntil(context) { gps.searches == 2 }
    }

    test("an entity that finished its route plans a new one when it is activated again") {
        val context = NavigationContext()
        val gps = RecordingGPS(emptyList())
        val activity = NavigationActivity(gps, spawn.toProperty())

        activity.activate(context, spawn.toProperty())
        activity.tickUntil(context) { activity.tick(context) == TickResult.IGNORED }
        gps.searches shouldBe 1

        activity.deactivate(context)
        activity.activate(context, activity.currentPosition)

        activity.tickUntil(context) { gps.searches == 2 }
    }
})
