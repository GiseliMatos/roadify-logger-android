package br.edu.utfpr.roadifylogger.data.model

data class RoutePoint(
    val latitude: Double,
    val longitude: Double,
    val isMarked: Boolean = false,
)
