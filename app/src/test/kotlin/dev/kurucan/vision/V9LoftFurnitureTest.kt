package dev.kurucan.vision
import org.junit.Test
import org.junit.Assert.*
class V9LoftFurnitureTest{
 @Test fun floorDestinations(){assertEquals(3,V9LoftFurniture.destinations.size);assertTrue(V9LoftFurniture.destinations.first().rest);V9LoftFurniture.destinations.forEach{assertEquals(it.point,V9Navigation.bounded(it.point))}}
}
