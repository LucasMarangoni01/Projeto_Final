package com.pbe.soda_caustica_flanges.service;
import com.pbe.soda_caustica_flanges.model.*;
import org.junit.jupiter.api.Test;
import java.time.LocalDateTime;
import static org.junit.jupiter.api.Assertions.*;
class EstadoTelemetriaServiceTest {
    @Test void comunicaSomenteComAmostraRecente(){
        Sensor s=new Sensor();s.setStatus(StatusSensor.INSTALADO);
        LocalDateTime t=LocalDateTime.now();
        assertEquals("AGUARDANDO_DADOS",EstadoTelemetriaService.comunicacao(s,t));
        s.registrarAmostraBancada(74,t);
        assertEquals("CONECTADO",EstadoTelemetriaService.comunicacao(s,t.plusSeconds(60)));
        assertEquals("SEM_COMUNICACAO",EstadoTelemetriaService.comunicacao(s,t.plusSeconds(61)));
        s.registrarAmostraBancada(76,t.plusSeconds(62));
        assertEquals("CONECTADO",EstadoTelemetriaService.comunicacao(s,t.plusSeconds(62)));
    }
    @Test void faixasDidaticasComHisterese(){
        assertEquals("NAO_CONFIGURADO",EstadoTelemetriaService.faixa(null,null,null,74));
        assertEquals("ATENCAO",EstadoTelemetriaService.faixa(null,350,650,350));
        assertEquals("ATENCAO",EstadoTelemetriaService.faixa("ATENCAO",350,650,340));
        assertEquals("ABAIXO_DO_LIMITE",EstadoTelemetriaService.faixa("ATENCAO",350,650,329));
        assertEquals("ELEVADA",EstadoTelemetriaService.faixa("ELEVADA",350,650,631));
    }
    @Test void transicoesPersistemUmaVezSemDuplicarMesmaFaixa(){
        var sensores=org.mockito.Mockito.mock(com.pbe.soda_caustica_flanges.repository.SensorRepository.class);
        var eventos=org.mockito.Mockito.mock(com.pbe.soda_caustica_flanges.repository.EventoTelemetriaRepository.class);
        var service=new EstadoTelemetriaService(sensores,eventos);
        Sensor s=new Sensor();s.setStatus(StatusSensor.INSTALADO);s.configurarFaixas(350,650);
        LocalDateTime t=LocalDateTime.now();
        for(int i=0;i<5;i++){
            int valor=new int[]{74,400,410,700,100}[i];
            LocalDateTime instante=t.plusSeconds(i);
            service.registrar(s,valor,instante);s.registrarAmostraBancada(valor,instante);
        }
        var captor=org.mockito.ArgumentCaptor.forClass(EventoTelemetria.class);
        org.mockito.Mockito.verify(eventos,org.mockito.Mockito.times(4)).save(captor.capture());
        assertEquals(java.util.List.of("COMUNICACAO_INICIADA","FAIXA_ATENCAO","FAIXA_ELEVADA","FAIXA_ABAIXO_DO_LIMITE"),
                captor.getAllValues().stream().map(EventoTelemetria::getTipo).toList());
    }
}
