package com.dannylombardo.gpstracker.racing

import java.util.Locale

/** Turns results and paths into short text for the database and back. Plain Kotlin so it's unit-tested. */
object RacingCodec {
    fun metrics(list: List<Metric>): String = list.joinToString(";") { m ->
        listOf(m.id, num(m.seconds), m.speed?.let(::num) ?: "", m.meters?.let(::num) ?: "").joinToString(",")
    }

    fun metrics(text: String): List<Metric> = text.split(';').mapNotNull { part ->
        val f = part.split(',')
        if (f.size < 2) return@mapNotNull null
        val s = f[1].toDoubleOrNull() ?: return@mapNotNull null
        Metric(f[0], s, f.getOrNull(2)?.toDoubleOrNull(), f.getOrNull(3)?.toDoubleOrNull())
    }

    fun trace(list: List<TracePoint>): String = list.joinToString(";") { "${num(it.t)},${num(it.speed)},${num(it.distance)}" }

    fun trace(text: String): List<TracePoint> = text.split(';').mapNotNull { part ->
        val f = part.split(',')
        if (f.size < 3) return@mapNotNull null
        TracePoint(f[0].toDoubleOrNull() ?: return@mapNotNull null, f[1].toDoubleOrNull() ?: 0.0, f[2].toDoubleOrNull() ?: 0.0)
    }

    fun path(list: List<PathPoint>): String = list.joinToString(";") { "${num(it.x)},${num(it.y)},${num(it.t)}" }

    fun path(text: String?): List<PathPoint> = text.orEmpty().split(';').mapNotNull { part ->
        val f = part.split(',')
        if (f.size < 3) return@mapNotNull null
        PathPoint(f[0].toDoubleOrNull() ?: return@mapNotNull null, f[1].toDoubleOrNull() ?: return@mapNotNull null, f[2].toDoubleOrNull() ?: return@mapNotNull null)
    }

    fun gates(list: List<Gate>): String = list.joinToString(";") { "${it.lat},${it.lon},${it.bearing ?: ""},${num(it.halfWidth)}" }

    fun gates(text: String?): List<Gate> = text.orEmpty().split(';').mapNotNull { part ->
        val f = part.split(',')
        if (f.size < 4) return@mapNotNull null
        Gate(f[0].toDoubleOrNull() ?: return@mapNotNull null, f[1].toDoubleOrNull() ?: return@mapNotNull null, f[2].toDoubleOrNull(), f[3].toDoubleOrNull() ?: 25.0)
    }

    fun numbers(list: List<Double>): String = list.joinToString(";") { num(it) }
    fun numbers(text: String?): List<Double> = text.orEmpty().split(';').mapNotNull { it.toDoubleOrNull() }

    private fun num(v: Double) = String.format(Locale.US, "%.3f", v).trimEnd('0').trimEnd('.').ifEmpty { "0" }
}
