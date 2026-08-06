package com.typewritermc.entity.entries.activity

import com.typewritermc.core.entries.Ref
import com.typewritermc.core.entries.emptyRef
import com.typewritermc.core.utils.point.World
import com.typewritermc.engine.paper.entry.entity.ActivityContext
import com.typewritermc.engine.paper.entry.entity.EntityState
import com.typewritermc.engine.paper.entry.entity.PositionProperty
import com.typewritermc.engine.paper.entry.entries.EntityInstanceEntry
import com.typewritermc.roadnetwork.RoadNetwork
import com.typewritermc.roadnetwork.RoadNetworkEntry
import com.typewritermc.roadnetwork.RoadNetworkManager
import com.typewritermc.roadnetwork.RoadNodeId
import io.kotest.core.spec.style.FunSpec
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.bukkit.entity.Player
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module

private class RouteContext : ActivityContext {
    override val instanceRef: Ref<out EntityInstanceEntry> = emptyRef()
    override val isViewed: Boolean = false
    override val viewers: List<Player> = emptyList()
    override val entityState: EntityState = EntityState()
}

// Searching a route is the only thing that looks the network up, so the lookup counts searches.
class RouteActivityResumeSpec : FunSpec({
    val world = World("route-world")
    val spawn = PositionProperty(world, 0.0, 64.0, 0.0, 0f, 0f)
    val network = emptyRef<RoadNetworkEntry>()
    val nodes = listOf(RoadNodeId(1))

    lateinit var manager: RoadNetworkManager

    beforeTest {
        manager = mockk { every { getNetworkOrNull(any()) } returns RoadNetwork() }
        startKoin {
            modules(module { single<RoadNetworkManager> { manager } })
        }
    }

    afterTest { stopKoin() }

    test("a patrol that is resumed does not search for a new route") {
        val context = RouteContext()
        val patrol = PatrolActivity(network, nodes, spawn) { _, index -> index }

        patrol.activate(context, spawn)
        patrol.deactivate(context)
        patrol.activate(context, spawn)

        verify(exactly = 1) { manager.getNetworkOrNull(any()) }
    }

    test("a path that is resumed does not search for a new route") {
        val context = RouteContext()
        val path = PathActivityEntry(roadNetwork = network, nodes = nodes).create(context, spawn)

        path.activate(context, spawn)
        path.deactivate(context)
        path.activate(context, spawn)

        verify(exactly = 1) { manager.getNetworkOrNull(any()) }
    }

    test("a random patrol that is resumed does not pick a new destination") {
        val context = RouteContext()
        val patrol = RandomPatrolActivity(network, radiusSquared = 100.0, startLocation = spawn)

        patrol.activate(context, spawn)
        patrol.deactivate(context)
        patrol.activate(context, spawn)

        verify(exactly = 1) { manager.getNetworkOrNull(any()) }
    }
})
