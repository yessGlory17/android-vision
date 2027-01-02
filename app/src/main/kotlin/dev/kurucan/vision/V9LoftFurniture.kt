package dev.kurucan.vision

/** Floor destinations near the panoramic furniture, not on top of it. */
object V9LoftFurniture {
    val destinations=listOf(
        V9Waypoints.Destination("Perto do sofá",V9Navigation.Point(-2.8f,-3.1f),true),
        V9Waypoints.Destination("Vista para o mar",V9Navigation.Point(0f,-4.8f),false),
        V9Waypoints.Destination("Ao lado da mesa",V9Navigation.Point(2.6f,-3.2f),false)
    )
}
