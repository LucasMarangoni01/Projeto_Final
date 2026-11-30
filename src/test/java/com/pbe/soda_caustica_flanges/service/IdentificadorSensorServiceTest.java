package com.pbe.soda_caustica_flanges.service;

import com.pbe.soda_caustica_flanges.model.SequenciaSensor;
import com.pbe.soda_caustica_flanges.repository.SensorRepository;
import com.pbe.soda_caustica_flanges.repository.SequenciaSensorRepository;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class IdentificadorSensorServiceTest {
    @Test
    void pulaCodigoLegadoOuArquivadoEUsaNumeroReservadoPeloBanco() {
        SequenciaSensorRepository sequencias = mock(SequenciaSensorRepository.class);
        SensorRepository sensores = mock(SensorRepository.class);
        SequenciaSensor primeiro = mock(SequenciaSensor.class);
        SequenciaSensor segundo = mock(SequenciaSensor.class);
        when(primeiro.getId()).thenReturn(1L);
        when(segundo.getId()).thenReturn(2L);
        when(sequencias.saveAndFlush(any(SequenciaSensor.class))).thenReturn(primeiro, segundo);
        when(sensores.existsByCodigoIdentificacaoIgnoreCase("SENSOR-0001")).thenReturn(true);
        IdentificadorSensorService service = new IdentificadorSensorService(sequencias, sensores);
        assertEquals("SENSOR-0002", service.gerar());
        verify(sequencias, times(2)).saveAndFlush(any(SequenciaSensor.class));
    }
}
