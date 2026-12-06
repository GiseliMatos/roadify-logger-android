package br.edu.utfpr.roadifylogger.ui.screens

import android.Manifest
import android.view.MotionEvent
import androidx.compose.ui.res.stringResource
import br.edu.utfpr.roadifylogger.R
import android.content.res.Configuration
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlin.math.roundToInt
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.viewinterop.AndroidView
import br.edu.utfpr.roadifylogger.data.repository.RecordingRepository
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.views.overlay.Marker
import org.osmdroid.util.GeoPoint
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import androidx.core.content.ContextCompat
import java.util.Locale

@Composable
fun DriveDashboardScreen(repository: RecordingRepository) {
    val state by repository.state.collectAsState()
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (it.values.any { granted -> granted }) repository.startGpsPreviewIfPermitted()
    }
    LaunchedEffect(repository) { repository.startGpsPreviewIfPermitted() }
    val configuration = LocalConfiguration.current
    // Use the actual available window bounds: some devices report portrait configuration
    // while the dashboard is hosted in a wide, letterboxed or multi-window area.
    val landscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val positionTitle = stringResource(R.string.drive_position)
    val gps = state.gps
    var followGps by remember { mutableStateOf(true) }
    val fresh = gps != null && System.currentTimeMillis() - gps.timestampMs in 0..15000
    val average = if (state.elapsedSeconds > 0) state.distanceMeters / state.elapsedSeconds * 3.6 else 0.0
    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.background))).padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        BoxWithConstraints(Modifier.weight(1f)) {
            val wide = landscape
            @Composable fun metrics(modifier: Modifier) {
                Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    DigitalSpeedPanel(
                        if (fresh) gps!!.speedMps * 3.6 else null,
                        Modifier.weight(1.5f).fillMaxWidth(),
                        label = stringResource(R.string.drive_current_speed),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DriveMetric(stringResource(R.string.drive_average), String.format(Locale.getDefault(), "%.1f", average), stringResource(R.string.unit_kmh), Modifier.weight(1f))
                        DriveMetric(stringResource(R.string.drive_distance), String.format(Locale.getDefault(), "%.2f", state.distanceMeters / 1000), stringResource(R.string.unit_km), Modifier.weight(1f))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.drive_duration), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
                        Text(String.format(Locale.getDefault(), "%02d:%02d:%02d", state.elapsedSeconds / 3600, state.elapsedSeconds / 60 % 60, state.elapsedSeconds % 60),
                            color = MaterialTheme.colorScheme.onSurface, fontFamily = FontFamily.Monospace, fontSize = 19.sp)
                    }
                }
            }
            @Composable fun map(modifier: Modifier) {
                Card(modifier, shape = RoundedCornerShape(24.dp)) {
                    Box {
                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            factory = { context ->
                                MapView(context).apply {
                                    setTileSource(TileSourceFactory.MAPNIK)
                                    setMultiTouchControls(true)
                                    controller.setZoom(17.0)
                                    setOnTouchListener { _, event ->
                                        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                                            followGps = false
                                        }
                                        false
                                    }
                                }
                            },
                            onRelease = { it.onDetach() },
                            update = { view ->
                                view.overlays.clear()
                                if (state.routePoints.isNotEmpty()) view.overlays.add(Polyline().apply {
                                    setPoints(state.routePoints.map { GeoPoint(it.latitude, it.longitude) })
                                    outlinePaint.color = android.graphics.Color.rgb(24, 160, 130)
                                    outlinePaint.strokeWidth = 12f
                                })
                                gps?.let { fix ->
                                    val position = GeoPoint(fix.latitude, fix.longitude)
                                    view.overlays.add(Marker(view).apply {
                                        this.position = position
                                        title = positionTitle
                                        icon = ContextCompat.getDrawable(
                                            view.context,
                                            R.drawable.ic_map_location_dot
                                        )
                                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                                    })
                                    if (followGps) view.controller.setCenter(position)
                                }
                                view.invalidate()
                            }
                        )
                        IconButton(
                            onClick = { followGps = true },
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(8.dp)
                                .background(
                                    MaterialTheme.colorScheme.surface,
                                    RoundedCornerShape(50)
                                )
                        ) {
                            Icon(
                                Icons.Filled.LocationOn,
                                contentDescription = stringResource(R.string.drive_recenter_map),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
            if (wide) Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                map(Modifier.weight(1f).fillMaxHeight())
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    DigitalSpeedPanel(
                        if (fresh) gps!!.speedMps * 3.6 else null,
                        Modifier.weight(1.5f).fillMaxWidth(),
                        label = stringResource(R.string.drive_current_speed), compact = true,
                    )
                    Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DriveMetric(
                            stringResource(R.string.drive_average),
                            String.format(Locale.getDefault(), "%.1f", average),
                            stringResource(R.string.unit_kmh),
                            Modifier.weight(1f).fillMaxHeight(),
                        )
                        DriveMetric(
                            stringResource(R.string.drive_distance),
                            String.format(Locale.getDefault(), "%.2f", state.distanceMeters / 1000),
                            stringResource(R.string.unit_km),
                            Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(stringResource(R.string.drive_duration), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                        Text(String.format(Locale.getDefault(), "%02d:%02d:%02d", state.elapsedSeconds / 3600, state.elapsedSeconds / 60 % 60, state.elapsedSeconds % 60),
                            color = MaterialTheme.colorScheme.onSurface, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                    }
                }
            } else Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DigitalSpeedPanel(
                    if (fresh) gps!!.speedMps * 3.6 else null,
                    Modifier.fillMaxWidth().weight(1f),
                    label = stringResource(R.string.drive_current_speed),
                )
                Row(Modifier.fillMaxWidth().weight(0.65f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DriveMetric(
                        stringResource(R.string.drive_average),
                        String.format(Locale.getDefault(), "%.1f", average),
                        stringResource(R.string.unit_kmh), Modifier.weight(1f).fillMaxHeight(),
                    )
                    DriveMetric(
                        stringResource(R.string.drive_distance),
                        String.format(Locale.getDefault(), "%.2f", state.distanceMeters / 1000),
                        stringResource(R.string.unit_km), Modifier.weight(1f).fillMaxHeight(),
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.drive_duration), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
                    Text(String.format(Locale.getDefault(), "%02d:%02d:%02d", state.elapsedSeconds / 3600, state.elapsedSeconds / 60 % 60, state.elapsedSeconds % 60),
                        color = MaterialTheme.colorScheme.onSurface, fontFamily = FontFamily.Monospace, fontSize = 14.sp)
                }
                map(Modifier.fillMaxWidth().weight(1.25f))
            }
        }
        if (!fresh) TextButton(onClick = { permission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) }) {
            Text(stringResource(R.string.drive_enable_gps), color = MaterialTheme.colorScheme.primary)
        }
        Text(stringResource(R.string.drive_attribution), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
    }
}

@Composable
private fun DriveMetric(label: String, value: String, unit: String, modifier: Modifier = Modifier) {
    Surface(modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(12.dp)) {
        Column(Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 6.dp), verticalArrangement = Arrangement.Center) {
            Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp, maxLines = 1)
            SevenSegmentDisplay(
                digits = value,
                description = "$label: $value $unit",
                modifier = Modifier.fillMaxWidth().weight(1f).padding(vertical = 2.dp),
            )
            Text(unit, color = MaterialTheme.colorScheme.primary, fontSize = 12.sp, maxLines = 1)
        }
    }
}

@Composable
private fun DigitalSpeedPanel(
    speed: Double?,
    modifier: Modifier = Modifier,
    label: String? = null,
    status: String? = null,
    compact: Boolean = false,
) {
    Surface(
        modifier = modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp)),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
    ) {
        BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = if (compact) 6.dp else 12.dp)) {
            val numberSize = minOf(maxHeight.value * 0.52f, maxWidth.value * 0.28f, 100f).coerceAtLeast(24f)
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(label ?: stringResource(R.string.drive_speed), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp, letterSpacing = 2.sp)
                    Text(status ?: if (speed != null) stringResource(R.string.drive_gps) else stringResource(R.string.drive_no_signal), color = MaterialTheme.colorScheme.primary, fontSize = 10.sp)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.Bottom) {
                    SevenSegmentSpeed(
                        speed = speed,
                        modifier = Modifier.width((numberSize * 1.9f).dp).height(numberSize.dp),
                    )
                    Text(stringResource(R.string.unit_kmh), Modifier.padding(start = 8.dp, bottom = 10.dp), color = MaterialTheme.colorScheme.primary, fontSize = 14.sp)
                }
                Box(Modifier.fillMaxWidth().height(2.dp).background(MaterialTheme.colorScheme.outlineVariant))
            }
        }
    }
}

// Segment order: top, upper right, lower right, bottom, lower left, upper left, middle.
private val digitSegments = listOf(
    setOf(0, 1, 2, 3, 4, 5), setOf(1, 2), setOf(0, 1, 6, 4, 3),
    setOf(0, 1, 6, 2, 3), setOf(5, 6, 1, 2), setOf(0, 5, 6, 2, 3),
    setOf(0, 5, 6, 4, 2, 3), setOf(0, 1, 2), setOf(0, 1, 2, 3, 4, 5, 6),
    setOf(0, 1, 2, 3, 5, 6),
)

@Composable
private fun SevenSegmentSpeed(speed: Double?, modifier: Modifier = Modifier) {
    val value = speed?.takeIf { it.isFinite() }?.coerceIn(0.0, 999.0)?.roundToInt()
    val digits = value?.toString()?.padStart(3, '0') ?: "---"
    val description = if (value != null) stringResource(R.string.drive_speed_accessibility, value) else stringResource(R.string.drive_no_signal)
    SevenSegmentDisplay(digits, description, modifier)
}

@Composable
private fun SevenSegmentDisplay(digits: String, description: String, modifier: Modifier = Modifier) {
    val activeColor = MaterialTheme.colorScheme.primary
    val inactiveColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.04f)
    Canvas(modifier.semantics { contentDescription = description }) {
        // Each digit occupies a 56 x 100 grid, with an eight-unit gap.
        val totalWidth = (digits.fold(0) { width, digit -> width + if (digit == '.' || digit == ',') 20 else 64 } - 8).coerceAtLeast(1).toFloat()
        val scale = minOf(size.width / totalWidth, size.height / 100f)
        val left = (size.width - totalWidth * scale) / 2
        val top = (size.height - 100f * scale) / 2
        fun horizontal(y: Float) = listOf(
            Offset(10f, y), Offset(46f, y), Offset(51f, y + 5f),
            Offset(46f, y + 10f), Offset(10f, y + 10f), Offset(5f, y + 5f),
        )
        fun vertical(x: Float, y: Float) = listOf(
            Offset(x + 5f, y), Offset(x + 10f, y + 5f), Offset(x + 10f, y + 35f),
            Offset(x + 5f, y + 40f), Offset(x, y + 35f), Offset(x, y + 5f),
        )
        val segments = listOf(horizontal(0f), vertical(46f, 7f), vertical(46f, 53f),
            horizontal(90f), vertical(0f, 53f), vertical(0f, 7f), horizontal(45f))
        var cursor = 0f
        digits.forEach { digit ->
            if (digit == '.' || digit == ',') {
                drawCircle(activeColor, radius = 5f * scale, center = Offset(left + (cursor + 5f) * scale, top + 94f * scale))
                if (digit == ',') {
                    drawLine(activeColor, Offset(left + (cursor + 5f) * scale, top + 94f * scale),
                        Offset(left + (cursor + 1f) * scale, top + 100f * scale), strokeWidth = 3f * scale)
                }
                cursor += 20f
                return@forEach
            }
            val active = digit.digitToIntOrNull()?.let { digitSegments[it] } ?: setOf(6)
            translate(left + cursor * scale, top) {
                segments.forEachIndexed { segment, points ->
                    val path = Path().apply {
                        moveTo(points.first().x * scale, points.first().y * scale)
                        points.drop(1).forEach { lineTo(it.x * scale, it.y * scale) }
                        close()
                    }
                    drawPath(path, if (segment in active) activeColor else inactiveColor)
                }
            }
            cursor += 64f
        }
    }
}
