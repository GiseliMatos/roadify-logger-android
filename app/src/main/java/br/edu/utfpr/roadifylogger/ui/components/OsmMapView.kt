package br.edu.utfpr.roadifylogger.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import br.edu.utfpr.roadifylogger.R
import br.edu.utfpr.roadifylogger.data.model.RoutePoint
import androidx.compose.ui.viewinterop.AndroidView
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.views.overlay.Marker
import androidx.core.content.ContextCompat

@Composable
fun OsmRouteMap(
    points: List<RoutePoint>,
    modifier: Modifier = Modifier
) {
    val markerTitle = stringResource(R.string.summary_map_marker)
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            MapView(ctx).apply {
                setTileSource(TileSourceFactory.MAPNIK)
                setMultiTouchControls(true)
                isTilesScaledToDpi = true
            }
        },
        update = { mapView ->
            mapView.overlays.clear()

            if (points.isNotEmpty()) {
                val geoPoints = points.map { GeoPoint(it.latitude, it.longitude) }

                // Draw the route polyline
                val polyline = Polyline().apply {
                    setPoints(geoPoints)
                    outlinePaint.color = android.graphics.Color.parseColor("#3F51B5") // Material Primary color approx
                    outlinePaint.strokeWidth = 12f
                }
                mapView.overlays.add(polyline)

                points.filter { it.isMarked }.forEach { point ->
                    val marker = Marker(mapView).apply {
                        position = GeoPoint(point.latitude, point.longitude)
                        icon = ContextCompat.getDrawable(
                            mapView.context,
                            R.drawable.ic_map_location_dot
                        )
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                        title = markerTitle
                    }
                    mapView.overlays.add(marker)
                }

                // Center map on the middle point of the route and zoom in
                val centerPoint = geoPoints[geoPoints.size / 2]
                mapView.controller.setZoom(15.0)
                mapView.controller.setCenter(centerPoint)
            } else {
                // Fallback default center if no points exist (e.g., Pato Branco region)
                mapView.controller.setZoom(5.0)
                mapView.controller.setCenter(GeoPoint(-26.2631, -53.0714))
            }
            mapView.invalidate()
        }
    )
}
