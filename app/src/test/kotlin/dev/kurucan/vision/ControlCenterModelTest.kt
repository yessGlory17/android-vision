package dev.kurucan.vision

import org.junit.Assert.*
import org.junit.Test

class ControlCenterModelTest {
    @Test fun unknownMeasurementsAreExplicit() {
        assertEquals("—",ControlCenterModel.battery(-1))
        assertEquals("—",ControlCenterModel.battery(101))
        assertEquals("80%",ControlCenterModel.battery(80))
        assertEquals("Aguardando leitura",ControlCenterModel.memory(DeviceMemory()))
    }
    @Test fun memoryUsesAvailableAndTotalGiB() {
        assertEquals("2.0 / 8.0 GiB",ControlCenterModel.memory(DeviceMemory(2147483648L,8589934592L,false)))
        assertEquals("0.0 / 8.0 GiB",ControlCenterModel.memory(DeviceMemory(-1,8589934592L,true)))
    }
    @Test fun renderModesCycleAndLabelsRemainBounded() {
        assertEquals(listOf(1,2,0),(0..2).map(ControlCenterModel::nextMode))
        assertEquals("Economia",ControlCenterModel.renderMode(2))
        assertEquals("Crítico",ControlCenterModel.thermal(3))
    }
    @Test fun monitorStatesRemainDistinct() {
        assertEquals("Min.",ControlCenterModel.monitorState(true,true,true))
        assertEquals("Ativo",ControlCenterModel.monitorState(false,true,true))
        assertEquals("Oculto",ControlCenterModel.monitorState(false,false,true))
        assertEquals("Aberto",ControlCenterModel.monitorState(false,false,false))
    }
}
