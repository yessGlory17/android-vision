package dev.kurucan.vision
import org.junit.Assert.*
import org.junit.Test
class SpatialTypographyTest {
    @Test fun textBudgetIncludesPadding() {
        for(w in listOf(.14f,.34f,.83f,.98f)) {
            val em=.035f
            val budget=SpatialTypography.maxEm(w,em)
            assertTrue((budget+(SpatialTypography.TEXT_PADDING+1)/SpatialTypography.TEXT_PX)*em<=w+.00001f)
        }
    }
    @Test fun hierarchyAndNarrowLimits() {
        assertTrue(SpatialTypography.MENU_TITLE>SpatialTypography.MENU_BODY)
        assertTrue(SpatialTypography.APP_NAME>SpatialTypography.APP_STATE)
        assertTrue(SpatialTypography.maxEm(.3f,.04f)<SpatialTypography.maxEm(.6f,.04f))
        assertEquals(.25f,SpatialTypography.maxEm(.3f,0f),0f)
    }
}
