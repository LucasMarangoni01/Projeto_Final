package com.pbe.soda_caustica_flanges.model;
import org.junit.jupiter.api.Test;
import java.time.LocalDateTime;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class EstadoAdcFlangeTest {
    @Test void faixaPersistidaAtualizaMapaSemCriarIncidente(){
        Sensor sensor=new Sensor();sensor.setTipo(TipoSensor.DETECCAO_GAS);sensor.setStatus(StatusSensor.INSTALADO);
        Flange flange=new Flange();flange.setId(1L);flange.setStatus(StatusFlange.NORMAL);
        LocalDateTime agora=LocalDateTime.now();sensor.registrarAmostraBancada(400,agora);
        for(String[] caso:new String[][]{{"ATENCAO","ADC_ATENCAO"},{"ELEVADA","ADC_CRITICO"},{"ABAIXO_DO_LIMITE","ADC_NORMAL"}}){
            sensor.setTelemetriaFaixa(caso[0]);
            var estado=EstadoVisualFlangeDTO.classificar(flange,List.of(),EstadoComunicacaoSensor.avaliar(List.of(sensor),Map.of(),agora,15));
            assertEquals(caso[1],estado.codigo());assertEquals(!caso[0].equals("ABAIXO_DO_LIMITE"),estado.alertaAtivo());
        }
        assertEquals("LEITURA_DESATUALIZADA",EstadoVisualFlangeDTO.classificar(flange,List.of(),EstadoComunicacaoSensor.avaliar(List.of(sensor),Map.of(),agora.plusSeconds(61),15)).codigo());
        assertEquals(StatusFlange.NORMAL,flange.getStatus());
    }
}
