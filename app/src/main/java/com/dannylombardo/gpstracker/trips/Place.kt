package com.dannylombardo.gpstracker.trips

/** A spot picked for a trip typed in by hand: a name to show, and where it is. */
data class Place(
    val name: String,
    /** The town or street under the name, when there is one. */
    val detail: String?,
    val latitude: Double,
    val longitude: Double,
)
