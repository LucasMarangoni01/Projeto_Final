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
    @Test void padroesEPersistenciaDeConfiguracaoPersonalizada(){
        Sensor s=new Sensor();s.setTipo(TipoSensor.INVENTARIO_GENERICO);s.antesDeCriar();
        assertEquals(350,s.getTelemetriaLimiteAviso());assertEquals(650,s.getTelemetriaLimiteElevado());
        s.configurarFaixas(200,500);s.inicializarFaixasAdc();
        assertEquals(200,s.getTelemetriaLimiteAviso());assertEquals(500,s.getTelemetriaLimiteElevado());
        assertThrows(IllegalArgumentException.class,()->s.configurarFaixas(400,400));
        assertThrows(IllegalArgumentException.class,()->s.configurarFaixas(null,650));
        assertThrows(IllegalArgumentException.class,()->s.configurarFaixas(350,1024));
        assertThrows(IllegalArgumentException.class,()->s.configurarFaixas(350,370));
        assertEquals(200,s.getTelemetriaLimiteAviso());
    }
    @Test void alteracaoEReinicioDeFaixasReclassificamSemInventarAmostra(){
        var sensores=org.mockito.Mockito.mock(com.pbe.soda_caustica_flanges.repository.SensorRepository.class);
        var eventos=org.mockito.Mockito.mock(com.pbe.soda_caustica_flanges.repository.EventoTelemetriaRepository.class);
        var service=new EstadoTelemetriaService(sensores,eventos);
        Sensor s=new Sensor();s.setId(1L);s.setTipo(TipoSensor.DETECCAO_GAS);s.setStatus(StatusSensor.INSTALADO);
        s.inicializarFaixasAdc();s.setTelemetriaFaixa("ABAIXO_DO_LIMITE");
        LocalDateTime t=LocalDateTime.now();s.registrarAmostraBancada(300,t);
        org.mockito.Mockito.when(sensores.findParaAlterar(1L)).thenReturn(java.util.Optional.of(s));
        service.configurar(1L,200,250);
        assertEquals("ELEVADA",s.getTelemetriaFaixa());assertEquals(t,s.getUltimaAmostraBancadaEm());
        service.restaurar(1L);
        assertEquals("ABAIXO_DO_LIMITE",s.getTelemetriaFaixa());assertEquals(t,s.getUltimaAmostraBancadaEm());
        service.restaurar(1L);
        var captor=org.mockito.ArgumentCaptor.forClass(EventoTelemetria.class);
        org.mockito.Mockito.verify(eventos,org.mockito.Mockito.times(2)).save(captor.capture());
        assertTrue(captor.getAllValues().stream().allMatch(e->"CONFIGURACAO".equals(e.getMotivo())));
    }
    @Test void padraoInicialNaoAlteraPersonalizacaoNemInventaAmostra(){
        var sensores=org.mockito.Mockito.mock(com.pbe.soda_caustica_flanges.repository.SensorRepository.class);
        var eventos=org.mockito.Mockito.mock(com.pbe.soda_caustica_flanges.repository.EventoTelemetriaRepository.class);
        var service=new EstadoTelemetriaService(sensores,eventos);
        Sensor a=new Sensor();a.setTipo(TipoSensor.DETECCAO_GAS);
        Sensor b=new Sensor();b.setTipo(TipoSensor.INVENTARIO_GENERICO);b.configurarFaixas(200,500);
        org.mockito.Mockito.when(sensores.idsSemFaixasValidas(org.mockito.ArgumentMatchers.anyList())).thenReturn(java.util.List.of(1L,2L));
        org.mockito.Mockito.when(sensores.findParaAlterar(1L)).thenReturn(java.util.Optional.of(a));
        org.mockito.Mockito.when(sensores.findParaAlterar(2L)).thenReturn(java.util.Optional.of(b));
        service.inicializarPadroes();service.inicializarPadroes();
        assertEquals(350,a.getTelemetriaLimiteAviso());assertEquals(650,a.getTelemetriaLimiteElevado());
        assertEquals(200,b.getTelemetriaLimiteAviso());assertEquals(500,b.getTelemetriaLimiteElevado());
        assertNull(a.getUltimaAmostraBancadaEm());org.mockito.Mockito.verifyNoInteractions(eventos);
    }
    @Test void cincoFaixasRespeitamLimitesEHisterese(){
        Sensor s=new Sensor();s.setTipo(TipoSensor.DETECCAO_GAS);s.inicializarFaixasAdc();
        assertEquals("ABAIXO_DO_LIMITE",EstadoTelemetriaService.faixaCinco(null,s,349));
        assertEquals("ATENCAO",EstadoTelemetriaService.faixaCinco(null,s,350));
        assertEquals("ADVERTENCIA",EstadoTelemetriaService.faixaCinco(null,s,500));
        assertEquals("ELEVADA",EstadoTelemetriaService.faixaCinco(null,s,650));
        assertEquals("EMERGENCIA",EstadoTelemetriaService.faixaCinco(null,s,850));
        assertEquals("EMERGENCIA",EstadoTelemetriaService.faixaCinco("EMERGENCIA",s,830));
        assertEquals("ELEVADA",EstadoTelemetriaService.faixaCinco("EMERGENCIA",s,829));
        assertThrows(IllegalArgumentException.class,()->s.configurarCinco(350,360,650,850));
        s.configurarFaixas(980,1023);
        assertNull(s.getTelemetriaLimiteEmergencia());
    }
    @Test void agrupaAgravamentoENormalizacaoSemDuplicarOcorrencia(){
        var sensores=org.mockito.Mockito.mock(com.pbe.soda_caustica_flanges.repository.SensorRepository.class);
        var eventos=org.mockito.Mockito.mock(com.pbe.soda_caustica_flanges.repository.EventoTelemetriaRepository.class);
        var service=new EstadoTelemetriaService(sensores,eventos);
        Sensor s=new Sensor();s.setTipo(TipoSensor.DETECCAO_GAS);s.setStatus(StatusSensor.INSTALADO);s.inicializarFaixasAdc();
        LocalDateTime t=LocalDateTime.now();
        int[] valores={350,500,650,850,880,100};
        for(int i=0;i<valores.length;i++){service.registrar(s,valores[i],t.plusSeconds(i));s.registrarAmostraBancada(valores[i],t.plusSeconds(i));}
        var captor=org.mockito.ArgumentCaptor.forClass(EventoTelemetria.class);
        org.mockito.Mockito.verify(eventos,org.mockito.Mockito.times(6)).save(captor.capture());
        var faixas=captor.getAllValues().stream().filter(e->e.getTipo().startsWith("FAIXA_")).toList();
        assertEquals(5,faixas.size());assertNotNull(faixas.getFirst().getOcorrenciaCodigo());
        assertTrue(faixas.stream().allMatch(e->e.getOcorrenciaCodigo().equals(faixas.getFirst().getOcorrenciaCodigo())));
        assertEquals(5L,faixas.getLast().getDuracaoSegundos());assertNull(s.getTelemetriaOcorrencia());
    }
    @Test void reclassificacaoNaoEncerraAteNovaLeituraReal(){
        var sensores=org.mockito.Mockito.mock(com.pbe.soda_caustica_flanges.repository.SensorRepository.class);
        var eventos=org.mockito.Mockito.mock(com.pbe.soda_caustica_flanges.repository.EventoTelemetriaRepository.class);
        var service=new EstadoTelemetriaService(sensores,eventos);
        Sensor s=new Sensor();s.setId(1L);s.setTipo(TipoSensor.DETECCAO_GAS);s.setStatus(StatusSensor.INSTALADO);s.inicializarFaixasAdc();
        org.mockito.Mockito.when(sensores.findParaAlterar(1L)).thenReturn(java.util.Optional.of(s));
        LocalDateTime t=LocalDateTime.now();
        service.registrar(s,400,t);s.registrarAmostraBancada(400,t);
        String codigo=s.getTelemetriaOcorrencia();assertNotNull(codigo);
        service.configurarCinco(1L,450,550,650,850);
        assertEquals(codigo,s.getTelemetriaOcorrencia());
        service.registrar(s,400,t.plusSeconds(2));s.registrarAmostraBancada(400,t.plusSeconds(2));
        assertNull(s.getTelemetriaOcorrencia());
        var captor=org.mockito.ArgumentCaptor.forClass(EventoTelemetria.class);
        org.mockito.Mockito.verify(eventos,org.mockito.Mockito.times(4)).save(captor.capture());
        assertNull(captor.getAllValues().get(2).getDuracaoSegundos());
        assertEquals(2L,captor.getAllValues().getLast().getDuracaoSegundos());
    }
}
