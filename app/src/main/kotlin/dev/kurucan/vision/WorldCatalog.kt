package dev.kurucan.vision

object WorldCatalog {
    const val BEACH = 0
    const val CAMERA = 3
    const val CINEMA = 5
    const val LOFT = 4
    val virtual = listOf(BEACH, CINEMA, LOFT)
    fun normalize(id: Int) = if (id == CAMERA || id == CINEMA || id == LOFT) id else BEACH
}
