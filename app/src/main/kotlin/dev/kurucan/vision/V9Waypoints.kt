package dev.kurucan.vision

/** Session-local floor destinations, not assumed furniture geometry. */
object V9Waypoints {
    data class Destination(val title:String,val point:V9Navigation.Point,val rest:Boolean=false)
    val destinations=listOf(
        Destination("Lado esquerdo",V9Navigation.Point(-2.65f,-2.4f)),
        Destination("Lado direito",V9Navigation.Point(2.65f,-2.4f)),
        Destination("Centro do espaço",V9Navigation.Point(0f,-2.25f)),
        Destination("Área de descanso esquerda",V9Navigation.Point(-1.65f,-3.15f),true),
        Destination("Área de descanso direita",V9Navigation.Point(1.65f,-3.15f),true)
    )
    fun resolve(from:V9Navigation.Point,viewer:V9Navigation.Point,destination:Destination,obstacles:List<V9Navigation.Obstacle>):V9Navigation.Point?{
        return V9Navigation.near(from,destination.point,viewer,obstacles)
    }
}
