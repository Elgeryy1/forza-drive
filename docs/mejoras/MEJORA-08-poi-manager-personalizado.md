# MEJORA-08 — POI Manager: añadir y editar destinos personalizados

| Campo | Valor |
|---|---|
| Prioridad | Media |
| Tipo | Frontend + Backend |
| Esfuerzo estimado | 1 día |

---

## Descripción

Actualmente los POIs de navegación son una lista hardcodeada de 11 lugares. Esta mejora permite al usuario:
1. Añadir nuevos POIs desde la posición actual del coche.
2. Editar el nombre de cualquier POI.
3. Eliminar POIs personalizados.
4. Importar coordenadas de un POI escribiéndolas manualmente.

---

## Implementación

### Paso 1 — Modelo de datos con Room

```kotlin
@Entity(tableName = "pois")
data class PoiEntity(
    @PrimaryKey val id: String,
    val name: String,
    val x: Float,
    val z: Float,
    val roadName: String = "",
    val isCustom: Boolean = true,  // false = POI del sistema, no editable
)
```

### Paso 2 — NavigationManager lee POIs combinados

```kotlin
// Cargar POIs del sistema + los personalizados de Room
val allNodes: StateFlow<List<RouteNode>> = combine(
    poiDao.getCustomPois(),
    flowOf(SYSTEM_NODES)  // los hardcodeados
) { custom, system ->
    system + custom.map { RouteNode(it.id, it.name, it.x, it.z, it.roadName, true) }
}.stateIn(scope, SharingStarted.Eagerly, SYSTEM_NODES)
```

### Paso 3 — UI para añadir POI

```kotlin
// En el dropdown de búsqueda, añadir botón "Guardar posición actual":
if (telemetryState.isActive) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF1A3A1A))
            .clickable { showAddPoiDialog = true }
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Default.Add, contentDescription = null, tint = Color(0xFF34A853))
        Spacer(Modifier.width(12.dp))
        Column {
            Text("Guardar posición actual", color = Color(0xFF34A853), fontWeight = FontWeight.Bold)
            Text(
                "X=${telemetryState.posX.format(1)}, Z=${telemetryState.posZ.format(1)}",
                color = Color(0xFF90A4AE),
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

// Dialog para nombrar el POI:
if (showAddPoiDialog) {
    var poiName by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { showAddPoiDialog = false },
        title = { Text("Nombrar destino", color = Color.White) },
        text = {
            OutlinedTextField(
                value = poiName,
                onValueChange = { poiName = it },
                label = { Text("Nombre del destino") },
                singleLine = true,
            )
        },
        confirmButton = {
            Button(onClick = {
                if (poiName.isNotBlank()) {
                    val id = "custom_${System.currentTimeMillis()}"
                    viewModel.addCustomPoi(PoiEntity(
                        id = id,
                        name = poiName,
                        x = telemetryState.posX,
                        z = telemetryState.posZ,
                    ))
                    showAddPoiDialog = false
                }
            }) { Text("Guardar") }
        },
        dismissButton = {
            TextButton(onClick = { showAddPoiDialog = false }) { Text("Cancelar") }
        }
    )
}
```

---

## Tests sugeridos

- Conducir a una curva específica → añadir POI "Curva favorita" → aparece en el buscador.
- Seleccionar el POI personalizado → la ruta azul debe llegar exactamente a ese punto.
- Eliminar el POI → desaparece del buscador sin afectar los POIs del sistema.
