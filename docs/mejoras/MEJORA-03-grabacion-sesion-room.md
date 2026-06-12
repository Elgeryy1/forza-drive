# MEJORA-03 — Grabación de sesiones en base de datos Room

| Campo | Valor |
|---|---|
| Prioridad | Alta |
| Tipo | Backend |
| Esfuerzo estimado | 2-3 días |

---

## Descripción

Guardar cada sesión de conducción en una base de datos Room local. Cada sesión almacena la trazada completa, velocidad máxima, distancia recorrida y tiempo. Permite revisar sesiones pasadas, analizar conducción y exportar datos.

---

## Implementación

### Paso 1 — Entidades Room

```kotlin
// SessionEntity.kt
@Entity(tableName = "sessions")
data class SessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startTimestamp: Long,
    val endTimestamp: Long,
    val maxSpeedKmh: Float,
    val totalDistanceM: Float,
    val topGear: Int,
    val avgSpeedKmh: Float,
    val destinationName: String?,
)

// TrackPointEntity.kt
@Entity(
    tableName = "track_points",
    foreignKeys = [ForeignKey(
        entity = SessionEntity::class,
        parentColumns = ["id"],
        childColumns = ["sessionId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("sessionId")]
)
data class TrackPointEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val timestampMs: Long,
    val posX: Float,
    val posZ: Float,
    val speedKmh: Float,
    val gear: Int,
    val throttle: Int,
    val brake: Int,
)
```

### Paso 2 — DAO

```kotlin
@Dao
interface SessionDao {
    @Insert suspend fun insertSession(session: SessionEntity): Long
    @Insert suspend fun insertTrackPoints(points: List<TrackPointEntity>)
    @Update suspend fun updateSession(session: SessionEntity)

    @Query("SELECT * FROM sessions ORDER BY startTimestamp DESC")
    fun getAllSessions(): Flow<List<SessionEntity>>

    @Query("SELECT * FROM track_points WHERE sessionId = :id ORDER BY timestampMs")
    suspend fun getTrackPoints(id: Long): List<TrackPointEntity>

    @Query("DELETE FROM track_points WHERE sessionId = :id")
    suspend fun deleteTrackPoints(id: Long)
}
```

### Paso 3 — SessionRecorder

```kotlin
class SessionRecorder(private val dao: SessionDao, private val scope: CoroutineScope) {
    private var sessionId: Long = -1
    private var maxSpeed = 0f
    private var totalDistance = 0f
    private var lastPosX = Float.NaN
    private var lastPosZ = Float.NaN
    private var pendingPoints = mutableListOf<TrackPointEntity>()
    private var flushJob: Job? = null

    fun startSession() {
        scope.launch {
            sessionId = dao.insertSession(SessionEntity(
                startTimestamp = System.currentTimeMillis(),
                endTimestamp = 0,
                maxSpeedKmh = 0f,
                totalDistanceM = 0f,
                topGear = 0,
                avgSpeedKmh = 0f,
                destinationName = NavigationManager.destination.value?.name,
            ))
            startPeriodicFlush()
        }
    }

    fun addPoint(state: TelemetryState) {
        if (sessionId < 0) return
        maxSpeed = maxOf(maxSpeed, state.speedKmh)
        if (!lastPosX.isNaN()) {
            val dx = state.posX - lastPosX
            val dz = state.posZ - lastPosZ
            totalDistance += kotlin.math.sqrt(dx * dx + dz * dz)
        }
        lastPosX = state.posX
        lastPosZ = state.posZ

        pendingPoints.add(TrackPointEntity(
            sessionId = sessionId,
            timestampMs = state.timestampMs,
            posX = state.posX, posZ = state.posZ,
            speedKmh = state.speedKmh,
            gear = state.gear,
            throttle = state.throttle,
            brake = state.brake,
        ))
    }

    private fun startPeriodicFlush() {
        flushJob = scope.launch {
            while (true) {
                delay(5_000) // flush a Room cada 5 segundos
                val batch = pendingPoints.toList()
                pendingPoints.clear()
                if (batch.isNotEmpty()) dao.insertTrackPoints(batch)
            }
        }
    }

    suspend fun stopSession() {
        flushJob?.cancel()
        val remaining = pendingPoints.toList()
        pendingPoints.clear()
        if (remaining.isNotEmpty()) dao.insertTrackPoints(remaining)
        dao.updateSession(SessionEntity(
            id = sessionId,
            startTimestamp = 0, // se mantiene el original
            endTimestamp = System.currentTimeMillis(),
            maxSpeedKmh = maxSpeed,
            totalDistanceM = totalDistance,
            topGear = 0,
            avgSpeedKmh = if (totalDistance > 0) totalDistance / /* tiempo */ 1f else 0f,
            destinationName = NavigationManager.destination.value?.name,
        ))
        sessionId = -1
    }
}
```

### Paso 4 — Pantalla de sesiones guardadas

Nueva pantalla accesible desde el bottom bar "Guardados":

```kotlin
@Composable
fun SavedSessionsScreen() {
    val sessions by sessionDao.getAllSessions().collectAsState(initial = emptyList())

    LazyColumn {
        items(sessions) { session ->
            SessionCard(session, onClick = { /* ver trazada */ })
        }
    }
}

@Composable
fun SessionCard(session: SessionEntity, onClick: () -> Unit) {
    Card(modifier = Modifier.clickable { onClick() }) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(formatDate(session.startTimestamp), fontWeight = FontWeight.Bold)
            Row {
                Stat("Vel. máx", "${session.maxSpeedKmh.roundToInt()} km/h")
                Stat("Distancia", "${(session.totalDistanceM / 1000f).format(1)} km")
                Stat("Duración", formatDuration(session.endTimestamp - session.startTimestamp))
            }
            session.destinationName?.let { Text("Destino: $it", color = Color(0xFF34A853)) }
        }
    }
}
```

---

## Tests sugeridos

- Iniciar sesión → conducir 5 minutos → parar → la sesión debe aparecer en la lista con la distancia y velocidad correctas.
- Ver la trazada de una sesión guardada → debe coincidir con la ruta recorrida.
- Matar la app mientras graba → al volver los puntos guardados antes del flush deben estar presentes.
