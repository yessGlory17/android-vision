package dev.kurucan.vision
import org.junit.Assert.*
import org.junit.Test
class ProductivityRoutesTest {
    private val native="com.openai.chatgpt/Main"
    private val chrome="com.android.chrome/Main"
    private val firefox="org.mozilla.firefox/Main"
    @Test fun restoresExistingPackageBeforeOpeningUnusedRoutes() {
        val running="com.android.chrome/Other"
        val routes=ProductivityRoutes.routes(listOf(native,chrome,firefox),listOf(running))
        assertEquals(ProductivityRoutes.Route(running,ProductivityRoutes.State.RESTORE),routes.first())
        assertEquals(3,routes.size)
        assertEquals(native,routes[1].component)
    }
    @Test fun fullWorkspaceNeverPlansNewDisplay() {
        val routes=ProductivityRoutes.routes(listOf(native,chrome,firefox),listOf(chrome,"other.a/Main","other.b/Main"))
        assertEquals(ProductivityRoutes.State.RESTORE,routes.first().state)
        assertTrue(routes.drop(1).all { it.state==ProductivityRoutes.State.FULL })
    }
    @Test fun unknownAppsAreExcludedAndSlotsHaveStableRoles() {
        assertTrue(ProductivityRoutes.routes(listOf("unknown/Main"),emptyList()).isEmpty())
        assertEquals(listOf("Pesquisa","Produção","Revisão"),(1..3).map(ProductivityRoutes::role))
        assertEquals(1,ProductivityRoutes.routes(listOf(chrome,"com.android.chrome/Other"),emptyList()).size)
    }
}
