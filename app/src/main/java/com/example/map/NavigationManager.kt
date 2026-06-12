package com.example.map

import android.content.Context
import android.speech.tts.TextToSpeech
import com.example.data.ForzaDatabase
import com.example.data.PoiEntity
import com.example.telemetry.TelemetryManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.PriorityQueue
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt

data class RouteNode(
    val id: String,
    val name: String,
    val x: Float,
    val z: Float,
    val roadName: String = "",
    val isPoi: Boolean = false,
    val isCustom: Boolean = false,
)

data class SpeedTrap(
    val id: String,
    val name: String,
    val x: Float,
    val z: Float,
    val limitKmh: Int
)

data class LapTime(
    val lapNumber: Int,
    val timeMs: Long,
    val maxSpeedKmh: Float,
    val avgSpeedKmh: Float,
)

private data class ImagePoint(val x: Float, val y: Float)
private data class GraphNode(val id: Int, val x: Float, val y: Float)
private data class GraphEdge(val from: Int, val to: Int, val type: String, val distance: Float)
private data class RoadSnap(val x: Float, val y: Float, val from: Int, val to: Int, val type: String, val distance: Float)
private data class QueueNode(val id: Int, val distance: Float) : Comparable<QueueNode> {
    override fun compareTo(other: QueueNode): Int = distance.compareTo(other.distance)
}

object NavigationManager {
    private val managerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var customPoiCollectionStarted = false

    private val systemNodes = listOf(
        RouteNode("festival", "Horizon Stage Japón", -119f, 3888f, "Asfalto", true),
        RouteNode("fuji", "Pico del Monte Fuji", -7104f, -1863f, "Montaña", true),
        RouteNode("kyoto", "Barrio Histórico de Kioto", 2500f, 1500f, "Ciudad", true),
        RouteNode("yokohama", "Puerto de Yokohama", 1200f, -3500f, "Costa", true),
        RouteNode("hakone", "Paso de Montaña Hakone", -4500f, -500f, "Montaña", true),
        RouteNode("osaka", "Centro de Osaka", 5000f, -1000f, "Ciudad", true),
        RouteNode("nagoya", "Circuito de Nagoya", 2000f, 4000f, "Circuito", true),
        RouteNode("shibuya", "Cruce de Shibuya", -2500f, 1000f, "Ciudad", true),
        RouteNode("akihabara", "Distrito de Akihabara", -1500f, 1500f, "Ciudad", true),
        RouteNode("haruna", "Pico del Monte Haruna", 4000f, 5000f, "Montaña", true),
        RouteNode("lake_ashi", "Vistas del Lago Ashi", -5500f, -1000f, "Lago Ashi", true)
    )

    private val _allNodes = MutableStateFlow(systemNodes)
    val allNodes: StateFlow<List<RouteNode>> = _allNodes.asStateFlow()
    val nodes: List<RouteNode>
        get() = _allNodes.value

    val speedTraps = listOf(
        SpeedTrap("trap_tokaido", "Radar Autopista Tokaido", 0f, 3000f, 150),
        SpeedTrap("trap_c1", "Radar C1 Loop Norte", 2000f, 1000f, 120),
        SpeedTrap("trap_shibuya", "Radar Cruce Shibuya", -2500f, 800f, 80),
        SpeedTrap("trap_fuji", "Radar Subida a Fuji", -6000f, -1500f, 90)
    )

    private val _nearSpeedTrap = MutableStateFlow<SpeedTrap?>(null)
    val nearSpeedTrap: StateFlow<SpeedTrap?> = _nearSpeedTrap.asStateFlow()

    private val _currentSpeedLimit = MutableStateFlow(120)
    val currentSpeedLimit: StateFlow<Int> = _currentSpeedLimit.asStateFlow()

    private var lastWarnedTrapId = ""

    private const val MAPGENIE_PIXEL_MIN = 2080768f
    private const val LAB_MAP_WIDTH = 2160f
    private const val LAB_TO_Z12_A = 0.70688367f
    private const val LAB_TO_Z12_B = 0.00036652f
    private const val LAB_TO_Z12_C = 1370.9325f
    private const val LAB_TO_Z12_D = 0.00004749f
    private const val LAB_TO_Z12_E = 0.70754216f
    private const val LAB_TO_Z12_F = 1089.5011f

    private val _destination = MutableStateFlow<RouteNode?>(null)
    val destination: StateFlow<RouteNode?> = _destination.asStateFlow()

    private val _activeRoute = MutableStateFlow<List<RouteNode>>(emptyList())
    val activeRoute: StateFlow<List<RouteNode>> = _activeRoute.asStateFlow()

    private val _currentInstruction = MutableStateFlow("Elige un destino")
    val currentInstruction: StateFlow<String> = _currentInstruction.asStateFlow()

    private val _distanceToDestination = MutableStateFlow(0f)
    val distanceToDestination: StateFlow<Float> = _distanceToDestination.asStateFlow()

    private val _lapTimes = MutableStateFlow<List<LapTime>>(emptyList())
    val lapTimes: StateFlow<List<LapTime>> = _lapTimes.asStateFlow()

    private val _currentLapElapsedMs = MutableStateFlow(0L)
    val currentLapElapsedMs: StateFlow<Long> = _currentLapElapsedMs.asStateFlow()

    private val lapDetector = LapDetector(
        finishX = systemNodes.first { it.id == "nagoya" }.x,
        finishZ = systemNodes.first { it.id == "nagoya" }.z,
        radiusM = 65f,
        onLapTimesChanged = { _lapTimes.value = it },
        onCurrentElapsedChanged = { _currentLapElapsedMs.value = it },
    )

    private var graphNodes = emptyList<GraphNode>()
    private var graph = emptyMap<Int, List<GraphEdge>>()
    private var edges = emptyList<GraphEdge>()
    private var loaded = false

    private var lastCalcTime = 0L
    private var lastCalcX = 0f
    private var lastCalcZ = 0f
    private var cachedImageRoute = emptyList<ImagePoint>()
    private var cachedStartSnapType = "asphalt"

    fun initialize(context: Context) {
        startCustomPoiCollection(context.applicationContext)
        if (loaded) return
        VoiceGuidanceManager.initialize(context)

        val json = context.assets.open("fh6_labsgg_roads.json").bufferedReader().use { it.readText() }
        val roads = JSONObject(json).getJSONArray("roads")
        val nodeByKey = mutableMapOf<String, GraphNode>()
        val mutableEdges = mutableListOf<GraphEdge>()

        fun nodeFor(point: JSONObject): GraphNode {
            val x = point.getDouble("x").toFloat()
            val y = point.getDouble("y").toFloat()
            val key = "${x.toInt()}_${y.toInt()}"
            return nodeByKey.getOrPut(key) { GraphNode(nodeByKey.size, x, y) }
        }

        for (i in 0 until roads.length()) {
            val road = roads.getJSONObject(i)
            val type = road.optString("type", "asphalt")
            val points = road.getJSONArray("points")
            var previous: GraphNode? = null
            for (j in 0 until points.length()) {
                val current = nodeFor(points.getJSONObject(j))
                val prev = previous
                if (prev != null && prev.id != current.id) {
                    val dist = imageDistance(prev.x, prev.y, current.x, current.y)
                    mutableEdges += GraphEdge(prev.id, current.id, type, dist)
                    mutableEdges += GraphEdge(current.id, prev.id, type, dist)
                }
                previous = current
            }
        }

        graphNodes = nodeByKey.values.sortedBy { it.id }
        edges = mutableEdges
        graph = edges.groupBy { it.from }
        loaded = true
    }

    fun addCustomPoi(context: Context, name: String, x: Float, z: Float, roadName: String = "Personalizado") {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        managerScope.launch {
            ForzaDatabase.get(context).poiDao().upsertPoi(
                PoiEntity(
                    id = "custom_${System.currentTimeMillis()}",
                    name = trimmed,
                    x = x,
                    z = z,
                    roadName = roadName,
                )
            )
        }
    }

    fun deleteCustomPoi(context: Context, id: String) {
        managerScope.launch {
            ForzaDatabase.get(context).poiDao().deletePoiById(id)
            if (_destination.value?.id == id) {
                selectDestination(null)
            }
        }
    }

    private fun startCustomPoiCollection(context: Context) {
        if (customPoiCollectionStarted) return
        customPoiCollectionStarted = true
        managerScope.launch {
            ForzaDatabase.get(context).poiDao().getCustomPois().collect { pois ->
                _allNodes.value = systemNodes + pois.map {
                    RouteNode(
                        id = it.id,
                        name = it.name,
                        x = it.x,
                        z = it.z,
                        roadName = it.roadName,
                        isPoi = true,
                        isCustom = true,
                    )
                }
            }
        }
    }

    fun selectDestination(poiId: String?) {
        cachedImageRoute = emptyList()
        lastCalcX = 0f
        lastCalcZ = 0f
        lastCalcTime = 0L
        lastWarnedTrapId = ""
        _nearSpeedTrap.value = null
        if (poiId == null) {
            _destination.value = null
            _activeRoute.value = emptyList()
            _currentInstruction.value = "Elige un destino"
            _distanceToDestination.value = 0f
            return
        }
        _destination.value = nodes.find { it.id == poiId }
        recalculateRoute()
    }

    fun updateCarPosition(
        carX: Float,
        carZ: Float,
        speedKmh: Float = TelemetryManager.state.value.speedKmh,
        timestampMs: Long = TelemetryManager.state.value.timestampMs,
    ) {
        updateSpeedTrapAndLimit(carX, carZ)
        lapDetector.update(carX, carZ, speedKmh, timestampMs.takeIf { it > 0L } ?: System.currentTimeMillis())

        val dest = _destination.value ?: return
        if (!loaded || graphNodes.isEmpty()) {
            _currentInstruction.value = "Cargando carreteras"
            return
        }

        val carImage = gameToImage(carX, carZ)
        val now = System.currentTimeMillis()
        val distFromLastCalc = sqrt((carX - lastCalcX) * (carX - lastCalcX) + (carZ - lastCalcZ) * (carZ - lastCalcZ))

        val shouldRecalculate = cachedImageRoute.isEmpty() ||
                (distFromLastCalc > 10f && now - lastCalcTime > 1500L) ||
                isFarFromCachedRoute(carImage, cachedImageRoute, 40f)

        if (shouldRecalculate) {
            val destImage = gameToImage(dest.x, dest.z)
            val startSnap = findClosestRoadSnap(carImage)
            val destSnap = findClosestRoadSnap(destImage)
            val routeIds = shortestPathBetweenSnaps(startSnap, destSnap)

            if (routeIds.isEmpty()) {
                _activeRoute.value = emptyList()
                _currentInstruction.value = "No hay ruta por carretera"
                _distanceToDestination.value = 0f
                cachedImageRoute = emptyList()
                return
            }

            cachedImageRoute = buildList {
                add(ImagePoint(startSnap.x, startSnap.y))
                routeIds.forEach { id ->
                    val n = graphNodes[id]
                    add(ImagePoint(n.x, n.y))
                }
                add(ImagePoint(destSnap.x, destSnap.y))
            }.sanitizeRoute()
            cachedStartSnapType = startSnap.type
            updateSpeedLimit(currentTrap = _nearSpeedTrap.value, roadType = cachedStartSnapType)

            lastCalcTime = now
            lastCalcX = carX
            lastCalcZ = carZ
        }

        val currentSnap = findClosestRouteSnap(carImage, cachedImageRoute, cachedStartSnapType)
        val displayRoute = sliceRouteFromSnap(carImage, currentSnap, cachedImageRoute)

        _activeRoute.value = displayRoute.mapIndexed { index, point ->
            val game = imageToGame(point)
            RouteNode("route_$index", "Ruta", game.x, game.y, roadLabel(currentSnap.type))
        }

        _distanceToDestination.value = routeImageDistance(displayRoute)

        val instruction = buildInstruction(carImage, currentSnap, displayRoute, dest)
        _currentInstruction.value = instruction

        val speakableKey = getSpeakableKey(instruction)
        VoiceGuidanceManager.speak(instruction, speakableKey)
    }

    private fun updateSpeedTrapAndLimit(carX: Float, carZ: Float) {
        var currentTrap: SpeedTrap? = null
        for (trap in speedTraps) {
            val dist = sqrt((carX - trap.x) * (carX - trap.x) + (carZ - trap.z) * (carZ - trap.z))
            if (dist < 250f) {
                currentTrap = trap
                if (trap.id != lastWarnedTrapId) {
                    lastWarnedTrapId = trap.id
                    VoiceGuidanceManager.speakWarning("Atención, radar de velocidad a 200 metros, límite ${trap.limitKmh} kilómetros por hora")
                }
                break
            }
        }
        if (currentTrap == null && lastWarnedTrapId.isNotEmpty()) {
            var farFromAll = true
            for (trap in speedTraps) {
                val dist = sqrt((carX - trap.x) * (carX - trap.x) + (carZ - trap.z) * (carZ - trap.z))
                if (dist < 350f) {
                    farFromAll = false
                    break
                }
            }
            if (farFromAll) {
                lastWarnedTrapId = ""
            }
        }
        _nearSpeedTrap.value = currentTrap
        updateSpeedLimit(currentTrap, cachedStartSnapType)
    }

    private fun updateSpeedLimit(currentTrap: SpeedTrap?, roadType: String) {
        _currentSpeedLimit.value = currentTrap?.limitKmh ?: when (roadType) {
            "dirt" -> 60
            "dirtSnow" -> 50
            else -> 120
        }
    }

    private fun recalculateRoute() {
        val state = TelemetryManager.state.value
        updateCarPosition(state.posX, state.posZ)
    }

    private fun isFarFromCachedRoute(car: ImagePoint, route: List<ImagePoint>, maxDistanceMeters: Float): Boolean {
        if (route.isEmpty()) return true
        val maxDistPixels = maxDistanceMeters / metersPerImagePixel()
        if (route.size < 2) {
            return imageDistance(car.x, car.y, route[0].x, route[0].y) > maxDistPixels
        }
        var minDistance = Float.MAX_VALUE

        for (i in 0 until route.size - 1) {
            val a = route[i]
            val b = route[i + 1]
            val dx = b.x - a.x
            val dy = b.y - a.y
            val lenSq = dx * dx + dy * dy
            val t = if (lenSq <= 0.0001f) 0f else (((car.x - a.x) * dx + (car.y - a.y) * dy) / lenSq).coerceIn(0f, 1f)
            val sx = a.x + dx * t
            val sy = a.y + dy * t
            val dist = imageDistance(car.x, car.y, sx, sy)
            if (dist < minDistance) {
                minDistance = dist
            }
        }
        return minDistance > maxDistPixels
    }

    private fun findClosestRouteSnap(car: ImagePoint, route: List<ImagePoint>, fallbackType: String): RoadSnap {
        if (route.isEmpty()) return RoadSnap(car.x, car.y, 0, 0, fallbackType, 0f)
        if (route.size < 2) {
            val pt = route[0]
            return RoadSnap(pt.x, pt.y, 0, 0, fallbackType, imageDistance(car.x, car.y, pt.x, pt.y))
        }
        var bestSnap: RoadSnap? = null
        var bestDistance = Float.MAX_VALUE

        for (i in 0 until route.size - 1) {
            val a = route[i]
            val b = route[i + 1]
            val dx = b.x - a.x
            val dy = b.y - a.y
            val lenSq = dx * dx + dy * dy
            val t = if (lenSq <= 0.0001f) 0f else (((car.x - a.x) * dx + (car.y - a.y) * dy) / lenSq).coerceIn(0f, 1f)
            val sx = a.x + dx * t
            val sy = a.y + dy * t
            val dist = imageDistance(car.x, car.y, sx, sy)
            if (dist < bestDistance) {
                bestDistance = dist
                bestSnap = RoadSnap(sx, sy, i, i + 1, fallbackType, dist)
            }
        }
        return bestSnap ?: RoadSnap(car.x, car.y, 0, 0, fallbackType, 0f)
    }

    private fun sliceRouteFromSnap(car: ImagePoint, snap: RoadSnap, route: List<ImagePoint>): List<ImagePoint> {
        if (route.isEmpty()) return listOf(car)
        if (route.size < 2) {
            return listOf(car, route[0])
        }
        val startIndex = snap.from
        return buildList {
            add(car)
            add(ImagePoint(snap.x, snap.y))
            for (i in (startIndex + 1) until route.size) {
                add(route[i])
            }
        }
    }

    private fun shortestPathBetweenSnaps(start: RoadSnap, end: RoadSnap): List<Int> {
        val candidates = listOf(start.from, start.to)
        val targets = setOf(end.from, end.to)
        var bestPath = emptyList<Int>()
        var bestDistance = Float.MAX_VALUE

        candidates.forEach { candidate ->
            val result = shortestPath(candidate, targets)
            val target = result.first
            val path = result.second
            if (target != null && path.isNotEmpty()) {
                val startExtra = imageDistance(start.x, start.y, graphNodes[candidate].x, graphNodes[candidate].y)
                val endExtra = imageDistance(end.x, end.y, graphNodes[target].x, graphNodes[target].y)
                val total = startExtra + endExtra + pathDistance(path)
                if (total < bestDistance) {
                    bestDistance = total
                    bestPath = path
                }
            }
        }

        return bestPath
    }

    private fun shortestPath(start: Int, targets: Set<Int>): Pair<Int?, List<Int>> {
        val dist = FloatArray(graphNodes.size) { Float.MAX_VALUE }
        val prev = IntArray(graphNodes.size) { -1 }
        val queue = PriorityQueue<QueueNode>()
        dist[start] = 0f
        queue += QueueNode(start, 0f)
        var reached: Int? = null

        while (queue.isNotEmpty()) {
            val current = queue.poll() ?: break
            if (current.distance > dist[current.id]) continue
            if (current.id in targets) {
                reached = current.id
                break
            }
            graph[current.id].orEmpty().forEach { edge ->
                val nextDistance = current.distance + edge.distance * roadCost(edge.type)
                if (nextDistance < dist[edge.to]) {
                    dist[edge.to] = nextDistance
                    prev[edge.to] = current.id
                    queue += QueueNode(edge.to, nextDistance)
                }
            }
        }

        val end = reached ?: return null to emptyList()
        val path = mutableListOf<Int>()
        var current = end
        while (current != -1) {
            path.add(0, current)
            current = prev[current]
        }
        return end to path
    }

    private fun findClosestRoadSnap(point: ImagePoint): RoadSnap {
        var best: RoadSnap? = null
        edges.forEach { edge ->
            val a = graphNodes[edge.from]
            val b = graphNodes[edge.to]
            val snap = snapToSegment(point.x, point.y, a, b, edge.type)
            if (best == null || snap.distance < best!!.distance) best = snap
        }
        return best ?: RoadSnap(point.x, point.y, 0, 0, "asphalt", Float.MAX_VALUE)
    }

    private fun snapToSegment(px: Float, py: Float, a: GraphNode, b: GraphNode, type: String): RoadSnap {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val lenSq = dx * dx + dy * dy
        val t = if (lenSq <= 0.0001f) 0f else (((px - a.x) * dx + (py - a.y) * dy) / lenSq).coerceIn(0f, 1f)
        val sx = a.x + dx * t
        val sy = a.y + dy * t
        return RoadSnap(sx, sy, a.id, b.id, type, imageDistance(px, py, sx, sy))
    }

    private fun buildInstruction(car: ImagePoint, snap: RoadSnap, route: List<ImagePoint>, dest: RouteNode): String {
        if (snap.distance > 55f) {
            val headingToRoad = atan2(snap.y - car.y, snap.x - car.x)
            val degrees = normalizeDegrees(Math.toDegrees(headingToRoad.toDouble()).toFloat())
            val direction = when {
                degrees in -22.5f..22.5f -> "el este"
                degrees in 22.5f..67.5f -> "el sureste"
                degrees in 67.5f..112.5f -> "el sur"
                degrees in 112.5f..157.5f -> "el suroeste"
                degrees in -67.5f..-22.5f -> "el noreste"
                degrees in -112.5f..-67.5f -> "el norte"
                degrees in -157.5f..-112.5f -> "el noroeste"
                else -> "el oeste"
            }
            val distMeters = (snap.distance * metersPerImagePixel()).toInt()
            return "Dirígete hacia $direction por ${formatDistance(distMeters.toFloat())} para volver a la carretera"
        }
        if (route.size < 4) return "Llegando a ${dest.name}"

        val next = route.drop(2).firstOrNull { imageDistance(snap.x, snap.y, it.x, it.y) > 18f } ?: route.last()
        val after = route.dropWhile { it != next }.drop(1).firstOrNull() ?: next
        val distToNext = imageDistance(snap.x, snap.y, next.x, next.y) * metersPerImagePixel()
        val turn = turnDirection(car, next, after)
        val road = roadLabel(snap.type)

        return if (distToNext < 180f) {
            when (turn) {
                Turn.LEFT -> "En ${formatDistance(distToNext)} gira a la izquierda"
                Turn.RIGHT -> "En ${formatDistance(distToNext)} gira a la derecha"
                Turn.SHARP_LEFT -> "En ${formatDistance(distToNext)} giro cerrado a la izquierda"
                Turn.SHARP_RIGHT -> "En ${formatDistance(distToNext)} giro cerrado a la derecha"
                Turn.STRAIGHT -> "Sigue por $road"
            }
        } else {
            "Sigue por $road ${formatDistance(distToNext)}"
        }
    }

    private enum class Turn { SHARP_LEFT, LEFT, STRAIGHT, RIGHT, SHARP_RIGHT }

    private fun turnDirection(car: ImagePoint, next: ImagePoint, after: ImagePoint): Turn {
        val headingToNext = atan2(next.y - car.y, next.x - car.x)
        val headingAfter = atan2(after.y - next.y, after.x - next.x)
        val angleDiff = normalizeDegrees(Math.toDegrees((headingAfter - headingToNext).toDouble()).toFloat())
        return when {
            angleDiff > 100f -> Turn.SHARP_LEFT
            angleDiff > 30f -> Turn.LEFT
            angleDiff < -100f -> Turn.SHARP_RIGHT
            angleDiff < -30f -> Turn.RIGHT
            else -> Turn.STRAIGHT
        }
    }

    private fun gameToImage(gameX: Float, gameZ: Float): ImagePoint {
        val mapPixel = CoordinateCalibration.gameToLatLng(gameX, gameZ)
        return mapPixelToLabImage(mapPixel.second.toFloat(), mapPixel.first.toFloat())
    }

    private fun imageToGame(point: ImagePoint): ImagePoint {
        val mapPixel = labImageToMapPixel(point)
        return mapPixelToGame(mapPixel.x, mapPixel.y)
    }

    private fun labImageToMapPixel(point: ImagePoint): ImagePoint {
        val z12X = LAB_TO_Z12_A * point.x + LAB_TO_Z12_B * point.y + LAB_TO_Z12_C
        val z12Y = LAB_TO_Z12_D * point.x + LAB_TO_Z12_E * point.y + LAB_TO_Z12_F
        return ImagePoint(MAPGENIE_PIXEL_MIN + z12X * 4f, MAPGENIE_PIXEL_MIN + z12Y * 4f)
    }

    private fun mapPixelToLabImage(pixelX: Float, pixelY: Float): ImagePoint {
        val z12X = (pixelX - MAPGENIE_PIXEL_MIN) / 4f
        val z12Y = (pixelY - MAPGENIE_PIXEL_MIN) / 4f
        val tx = z12X - LAB_TO_Z12_C
        val ty = z12Y - LAB_TO_Z12_F
        val det = LAB_TO_Z12_A * LAB_TO_Z12_E - LAB_TO_Z12_B * LAB_TO_Z12_D
        val x = (tx * LAB_TO_Z12_E - LAB_TO_Z12_B * ty) / det
        val y = (LAB_TO_Z12_A * ty - tx * LAB_TO_Z12_D) / det
        return ImagePoint(x, y)
    }

    private fun mapPixelToGame(pixelX: Float, pixelY: Float): ImagePoint {
        val gx1 = TelemetryManager.gameX1.value
        val gz1 = TelemetryManager.gameZ1.value
        val py1 = TelemetryManager.lat1.value.toFloat()
        val px1 = TelemetryManager.lng1.value.toFloat()
        val gx2 = TelemetryManager.gameX2.value
        val gz2 = TelemetryManager.gameZ2.value
        val py2 = TelemetryManager.lat2.value.toFloat()
        val px2 = TelemetryManager.lng2.value.toFloat()
        val mX = if (abs(gx2 - gx1) > 1e-6f) (px2 - px1) / (gx2 - gx1) else 0.37235454f
        val mZ = if (abs(gz2 - gz1) > 1e-6f) (py2 - py1) / (gz2 - gz1) else -0.37223944f
        val bX = px1 - mX * gx1
        val bY = py1 - mZ * gz1
        return ImagePoint((pixelX - bX) / mX, (pixelY - bY) / mZ)
    }

    private fun routeImageDistance(points: List<ImagePoint>): Float {
        var total = 0f
        for (i in 0 until points.size - 1) total += imageDistance(points[i].x, points[i].y, points[i + 1].x, points[i + 1].y)
        return total * metersPerImagePixel()
    }

    private fun pathDistance(path: List<Int>): Float {
        var total = 0f
        for (i in 0 until path.size - 1) {
            val a = graphNodes[path[i]]
            val b = graphNodes[path[i + 1]]
            total += imageDistance(a.x, a.y, b.x, b.y)
        }
        return total
    }

    private fun roadCost(type: String): Float {
        val mode = TelemetryManager.routingMode.value
        return when (type) {
            "dirt" -> when (mode) {
                1 -> 15f
                2 -> 0.5f
                else -> 1.25f
            }
            "dirtSnow" -> when (mode) {
                1 -> 18f
                2 -> 0.4f
                else -> 1.45f
            }
            else -> 1f
        }
    }

    private fun roadLabel(type: String): String = when (type) {
        "dirt" -> "camino de tierra"
        "dirtSnow" -> "ruta secundaria"
        else -> "carretera"
    }

    private fun metersPerImagePixel(): Float {
        val left = labImageToMapPixel(ImagePoint(0f, 0f))
        val right = labImageToMapPixel(ImagePoint(LAB_MAP_WIDTH, 0f))
        val worldWidth = abs(mapPixelToGame(right.x, right.y).x - mapPixelToGame(left.x, left.y).x)
        return worldWidth / LAB_MAP_WIDTH
    }

    private fun List<ImagePoint>.sanitizeRoute(): List<ImagePoint> {
        if (size <= 3) return this
        val withoutTinySteps = mutableListOf<ImagePoint>()
        forEach { point ->
            if (withoutTinySteps.isEmpty() || imageDistance(withoutTinySteps.last().x, withoutTinySteps.last().y, point.x, point.y) > 2f) {
                withoutTinySteps += point
            }
        }

        val result = mutableListOf<ImagePoint>()
        withoutTinySteps.forEach { point ->
            val loopStart = result.indexOfLast { imageDistance(it.x, it.y, point.x, point.y) < 8f }
            if (loopStart >= 0 && result.size - loopStart > 4) {
                while (result.size > loopStart + 1) result.removeAt(result.lastIndex)
            } else {
                result += point
            }
        }
        return result
    }

    private fun imageDistance(x1: Float, y1: Float, x2: Float, y2: Float): Float {
        val dx = x1 - x2
        val dy = y1 - y2
        return sqrt(dx * dx + dy * dy)
    }

    private fun normalizeDegrees(value: Float): Float {
        var normalized = (value + 180f) % 360f - 180f
        if (normalized < -180f) normalized += 360f
        return normalized
    }

    private fun formatDistance(meters: Float): String {
        return if (meters >= 950f) {
            String.format(java.util.Locale.US, "%.1f km", meters / 1000f)
        } else {
            "${((meters / 10f).toInt() * 10).coerceAtLeast(10)} m"
        }
    }

    private fun getSpeakableKey(instruction: String): String {
        return instruction
            .replace(Regex("\\d+\\s*(m|km)"), "")
            .replace(Regex("En\\s+"), "")
            .replace(Regex("por\\s+para"), "para")
            .trim()
    }
}

private class LapDetector(
    private val finishX: Float,
    private val finishZ: Float,
    private val radiusM: Float,
    private val onLapTimesChanged: (List<LapTime>) -> Unit,
    private val onCurrentElapsedChanged: (Long) -> Unit,
) {
    private var lapStart = 0L
    private var inZone = false
    private var lapCount = 0
    private var bestLapMs = Long.MAX_VALUE
    private var lapMaxSpeed = 0f
    private var lapSpeedSum = 0f
    private var lapSamples = 0
    private val mutableLapTimes = mutableListOf<LapTime>()

    fun update(carX: Float, carZ: Float, speedKmh: Float, timestampMs: Long): LapTime? {
        if (speedKmh < 20f) return null
        val dx = carX - finishX
        val dz = carZ - finishZ
        val nowInZone = sqrt(dx * dx + dz * dz) < radiusM

        if (lapStart > 0L) {
            lapMaxSpeed = maxOf(lapMaxSpeed, speedKmh)
            lapSpeedSum += speedKmh
            lapSamples++
            onCurrentElapsedChanged((timestampMs - lapStart).coerceAtLeast(0L))
        }

        return if (nowInZone && !inZone && lapStart > 0L) {
            val elapsed = (timestampMs - lapStart).coerceAtLeast(0L)
            lapCount++
            val lap = LapTime(
                lapNumber = lapCount,
                timeMs = elapsed,
                maxSpeedKmh = lapMaxSpeed,
                avgSpeedKmh = if (lapSamples > 0) lapSpeedSum / lapSamples else 0f,
            )
            mutableLapTimes.add(lap)
            if (elapsed < bestLapMs) bestLapMs = elapsed
            onLapTimesChanged(mutableLapTimes.toList())
            resetLapStats(timestampMs)
            inZone = true
            lap
        } else {
            if (!nowInZone) inZone = false
            if (lapStart == 0L && nowInZone) {
                resetLapStats(timestampMs)
                inZone = true
            }
            null
        }
    }

    private fun resetLapStats(timestampMs: Long) {
        lapStart = timestampMs
        lapMaxSpeed = 0f
        lapSpeedSum = 0f
        lapSamples = 0
        onCurrentElapsedChanged(0L)
    }
}

object VoiceGuidanceManager : TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var isInitialized = false
    private var lastSpokenKey = ""

    fun initialize(context: Context) {
        if (tts != null) return
        tts = TextToSpeech(context.applicationContext, this)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.let {
                val result = it.setLanguage(Locale.forLanguageTag("es-ES"))
                if (result != TextToSpeech.LANG_MISSING_DATA && result != TextToSpeech.LANG_NOT_SUPPORTED) {
                    isInitialized = true
                }
            }
        }
    }

    fun speak(text: String, key: String) {
        if (!isInitialized) return
        if (key == lastSpokenKey) return
        lastSpokenKey = key
        
        val speakText = text
            .replace(" m ", " metros ")
            .replace(" m", " metros")
            .replace(" km ", " kilómetros ")
            .replace(" km", " kilómetros")
            
        tts?.speak(speakText, TextToSpeech.QUEUE_FLUSH, null, null)
    }

    fun speakWarning(text: String) {
        if (!isInitialized) return
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, null)
    }

    fun shutdown() {
        tts?.shutdown()
        tts = null
        isInitialized = false
    }
}
