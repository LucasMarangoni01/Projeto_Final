package com.pbe.soda_caustica_flanges.service;

import com.pbe.soda_caustica_flanges.model.*;
import com.pbe.soda_caustica_flanges.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class SensorServiceEscopoGasTest {
    private SensorRepository sensores;
    private FlangeRepository flanges;
    private SensorService servico;
    @BeforeEach void preparar() {
        sensores = mock(SensorRepository.class);
        flanges = mock(FlangeRepository.class);
        servico = new SensorService(sensores, flanges);
    }
    private SensorDTO dados() {
        SensorDTO dto = new SensorDTO();
        dto.setNomeSensor("Dispositivo A");
        dto.setTipoDescritivo("Tipo personalizado");
        dto.setModelo("Modelo X");
        dto.setCodigoIdentificacao("livre-01");
        return dto;
    }
    @Test void tipoLivreNaoHabilitaPerfilLegadoMesmoComParametroForjado() {
        SensorDTO dto = dados();
        dto.setTipo(TipoSensor.TEMPERATURA_SUPERFICIE);
        when(sensores.saveAndFlush(any(Sensor.class))).thenAnswer(i -> i.getArgument(0));
        Sensor salvo = servico.salvar(dto);
        assertEquals(TipoSensor.INVENTARIO_GENERICO, salvo.getTipo());
        assertEquals("Tipo personalizado", salvo.getTipoDescritivo());
        assertEquals("Dispositivo A", salvo.getNomeSensor());
        assertEquals("LIVRE-01", salvo.getCodigoIdentificacao());
        assertNull(salvo.getFlange());
        assertNull(salvo.getTokenHardwareHash());
        assertFalse(servico.validarTokenHardware(salvo,"teste"));
        verifyNoInteractions(flanges);
    }
    @Test void rejeitaIdentificadorDuplicado() {
        when(sensores.existsByCodigoIdentificacaoIgnoreCase("LIVRE-01")).thenReturn(true);
        assertThrows(IllegalArgumentException.class, () -> servico.salvar(dados()));
        verify(sensores,never()).saveAndFlush(any());
    }
    @Test void exigeCamposLivres() {
        SensorDTO dto = dados(); dto.setTipoDescritivo(" ");
        assertThrows(IllegalArgumentException.class, () -> servico.salvar(dto));
        verifyNoInteractions(sensores);
    }
    @Test void historicoLegadoMantemPerfilEIdentificador() {
        Flange flange = new Flange(); flange.setId(9L);
        Sensor sensor = new Sensor(); sensor.setId(3L); sensor.setFlange(flange);
        sensor.setCodigoIdentificacao("OLD-03"); sensor.setModelo("Modelo antigo");
        sensor.setTipo(TipoSensor.TEMPERATURA_SUPERFICIE);
        SensorDTO dto = new SensorDTO(sensor); dto.setTipoDescritivo("Tipo atualizado");
        when(sensores.findParaAlterar(3L)).thenReturn(Optional.of(sensor));
        when(flanges.findParaAlterar(9L)).thenReturn(Optional.of(flange));
        when(sensores.saveAndFlush(any(Sensor.class))).thenAnswer(i -> i.getArgument(0));
        assertEquals(TipoSensor.TEMPERATURA_SUPERFICIE, servico.salvar(dto).getTipo());
        assertEquals("Tipo atualizado",sensor.getTipoDescritivo());
        dto.setCodigoIdentificacao("OUTRO");
        assertThrows(IllegalArgumentException.class, () -> servico.salvar(dto));
    }
    @Test void exclusaoLogicaExigeDesvinculacao() {
        Sensor sensor = new Sensor(); sensor.setId(4L); sensor.setTipo(TipoSensor.INVENTARIO_GENERICO);
        Flange flange = new Flange(); flange.setId(9L); sensor.setFlange(flange);
        when(sensores.findParaAlterar(4L)).thenReturn(Optional.of(sensor));
        assertThrows(IllegalArgumentException.class, () -> servico.excluir(4L));
        sensor.setFlange(null);
        servico.excluir(4L);
        assertTrue(sensor.isArquivado());
        assertEquals(StatusSensor.DESATIVADO,sensor.getStatus());
        verify(sensores).saveAndFlush(sensor);
        verify(sensores,never()).delete(any(Sensor.class));
    }
    @Test void naoEmiteTokenParaCadastroGenericoOuGas() {
        for (TipoSensor perfil : new TipoSensor[]{TipoSensor.INVENTARIO_GENERICO,TipoSensor.DETECCAO_GAS}) {
            Sensor sensor = new Sensor(); sensor.setId(12L);sensor.setTipo(perfil);
            sensor.setStatus(StatusSensor.INSTALADO);
            when(sensores.findById(12L)).thenReturn(Optional.of(sensor));
            assertThrows(IllegalArgumentException.class, () -> servico.gerarTokenHardware(12L));
        }
        verify(sensores,never()).save(any(Sensor.class));
    }
}
