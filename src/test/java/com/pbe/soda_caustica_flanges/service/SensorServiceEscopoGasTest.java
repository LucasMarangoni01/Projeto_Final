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
    private IdentificadorSensorService identificadores;
    private SensorService servico;
    @BeforeEach void preparar() {
        sensores = mock(SensorRepository.class);
        identificadores = mock(IdentificadorSensorService.class);
        servico = new SensorService(sensores, identificadores);
    }
    private SensorDTO dados() {
        SensorDTO dto = new SensorDTO();
        dto.setNomeSensor("Dispositivo A");
        dto.setTipoDescritivo("Tipo personalizado");
        dto.setModelo("Modelo X");

        return dto;
    }
    @Test void tipoLivreNaoHabilitaPerfilLegadoMesmoComParametroForjado() {
        SensorDTO dto = dados();
        dto.setTipo(TipoSensor.TEMPERATURA_SUPERFICIE);
        dto.setFlangeId(99L);
        dto.setStatus(StatusSensor.INSTALADO);
        dto.setCodigoIdentificacao("FORJADO");
        when(identificadores.gerar()).thenReturn("SENSOR-0001");
        when(sensores.saveAndFlush(any(Sensor.class))).thenAnswer(i -> i.getArgument(0));
        Sensor salvo = servico.salvar(dto);
        assertEquals(TipoSensor.INVENTARIO_GENERICO, salvo.getTipo());
        assertEquals("Tipo personalizado", salvo.getTipoDescritivo());
        assertEquals("Dispositivo A", salvo.getNomeSensor());
        assertEquals("SENSOR-0001", salvo.getCodigoIdentificacao());
        assertEquals(StatusSensor.CADASTRADO, salvo.getStatus());
        assertNull(salvo.getFlange());
        assertNull(salvo.getTokenHardwareHash());
        assertFalse(servico.validarTokenHardware(salvo,"teste"));
        verify(identificadores).gerar();
    }
    @Test void naoAceitaIdentificadorEnviadoPeloCliente() {
        SensorDTO dto = dados();
        dto.setCodigoIdentificacao("ID-CLIENTE");
        when(identificadores.gerar()).thenReturn("SENSOR-0042");
        when(sensores.saveAndFlush(any(Sensor.class))).thenAnswer(i -> i.getArgument(0));
        assertEquals("SENSOR-0042", servico.salvar(dto).getCodigoIdentificacao());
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
        when(sensores.saveAndFlush(any(Sensor.class))).thenAnswer(i -> i.getArgument(0));
        assertEquals(TipoSensor.TEMPERATURA_SUPERFICIE, servico.salvar(dto).getTipo());
        assertEquals("Tipo atualizado",sensor.getTipoDescritivo());
        dto.setCodigoIdentificacao("OUTRO");
        dto.setFlangeId(null);
        dto.setStatus(StatusSensor.DESATIVADO);
        assertEquals("OLD-03", servico.salvar(dto).getCodigoIdentificacao());
        assertSame(flange, sensor.getFlange());
        assertEquals(StatusSensor.CADASTRADO, sensor.getStatus());
        verifyNoInteractions(identificadores);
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
    @Test void naoEmiteTokenParaCadastroSemFlangeAtiva() {
        for (TipoSensor perfil : new TipoSensor[]{TipoSensor.INVENTARIO_GENERICO,TipoSensor.DETECCAO_GAS}) {
            Sensor sensor = new Sensor(); sensor.setId(12L);sensor.setTipo(perfil);
            sensor.setStatus(StatusSensor.INSTALADO);
            when(sensores.findParaAlterar(12L)).thenReturn(Optional.of(sensor));
            assertThrows(IllegalArgumentException.class, () -> servico.gerarTokenHardware(12L));
        }
        verify(sensores,never()).save(any(Sensor.class));
    }
}
