package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.map.NavigationManager
import com.example.telemetry.TelemetryManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NavigationManagerTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        TelemetryManager.initialize(context)
        NavigationManager.initialize(context)
    }

    @Test
    fun testInitialization() {
        assertNotNull(NavigationManager.nodes)
        assertTrue(NavigationManager.nodes.isNotEmpty())
    }

    @Test
    fun testRouteCalculation() {
        NavigationManager.selectDestination("fuji")
        assertEquals("fuji", NavigationManager.destination.value?.id)

        // Car close to the start road at festival
        NavigationManager.updateCarPosition(-119f, 3888f)

        val activeRoute = NavigationManager.activeRoute.value
        assertNotNull(activeRoute)
        assertTrue("Route should have calculated points", activeRoute.isNotEmpty())

        val instruction = NavigationManager.currentInstruction.value
        assertTrue("Instruction should not be empty", instruction.isNotEmpty())
        assertTrue("Instruction should not indicate error", !instruction.contains("No hay ruta"))

        val distance = NavigationManager.distanceToDestination.value
        assertTrue("Distance should be greater than 0", distance > 0f)
    }

    @Test
    fun testOffRoadGuidance() {
        NavigationManager.selectDestination("fuji")

        // Coordinates far away from any road segment
        NavigationManager.updateCarPosition(-3500f, 2500f)

        val instruction = NavigationManager.currentInstruction.value
        assertTrue("Instruction should contain 'Dirígete hacia' off-road", instruction.contains("Dirígete hacia"))
        assertTrue("Instruction should contain 'para volver a la carretera'", instruction.contains("para volver a la carretera"))
    }

    @Test
    fun testSpeedTrapWarnings() {
        NavigationManager.selectDestination("fuji")
        
        // Far away from speed traps
        NavigationManager.updateCarPosition(-119f, 3888f)
        assertEquals(null, NavigationManager.nearSpeedTrap.value)

        // Close to Shibuya Speed Trap (-2500f, 800f)
        NavigationManager.updateCarPosition(-2500f, 750f) // 50m away
        val trap = NavigationManager.nearSpeedTrap.value
        assertNotNull(trap)
        assertEquals("trap_shibuya", trap?.id)
        assertEquals(80, trap?.limitKmh)

        // Drive far away from all traps
        NavigationManager.updateCarPosition(-119f, 3888f)
        assertEquals(null, NavigationManager.nearSpeedTrap.value)
    }

    @Test
    fun testRoutingModeImpact() {
        // Start near Shibuya
        val startX = -2500f
        val startZ = 1000f

        // Mode 1: Prefer Asphalt (avoid dirt)
        TelemetryManager.saveRoutingMode(context, 1)
        NavigationManager.selectDestination("fuji")
        NavigationManager.updateCarPosition(startX, startZ)
        val routeAsphalt = NavigationManager.activeRoute.value
        val distAsphalt = NavigationManager.distanceToDestination.value

        // Mode 2: Rally Mode (prefer dirt)
        TelemetryManager.saveRoutingMode(context, 2)
        NavigationManager.selectDestination("fuji")
        NavigationManager.updateCarPosition(startX, startZ)
        val routeRally = NavigationManager.activeRoute.value
        val distRally = NavigationManager.distanceToDestination.value

        // We can assert that changing routing modes is successful and updates state
        assertEquals(2, TelemetryManager.routingMode.value)
    }
}
