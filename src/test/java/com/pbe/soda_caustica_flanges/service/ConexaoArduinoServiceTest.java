package com.pbe.soda_caustica_flanges.service;
import com.pbe.soda_caustica_flanges.integration.PortasArduino;
import com.pbe.soda_caustica_flanges.repository.ConfiguracaoSerialRepository;
import org.junit.jupiter.api.Test;
import java.nio.charset.StandardCharsets;
import java.util.List;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import static org.junit.jupiter.api.Assertions.*;
class ConexaoArduinoServiceTest {
    @Test void doisArduinosIndependentesSemDuplicarPortaOuSensor(){
        var portas=mock(PortasArduino.class);var auth=mock(AutorizacaoSerialService.class);
        var telemetria=mock(TelemetriaBancadaService.class);var configs=mock(ConfiguracaoSerialRepository.class);
        var a=mock(PortasArduino.Conexao.class);var b=mock(PortasArduino.Conexao.class);var reconectado=mock(PortasArduino.Conexao.class);
        var service=spy(new ConexaoArduinoService(portas,auth,telemetria,configs));
        try{
            doReturn(1000L).when(service).agoraMillis();
            when(portas.listar()).thenReturn(List.of(new PortasArduino.Porta("COM3","Arduino"),new PortasArduino.Porta("COM4","Arduino")));
            when(portas.abrir("COM3")).thenReturn(a,reconectado);when(portas.abrir("COM4")).thenReturn(b);
            when(auth.autorizar("admin",1L)).thenReturn(new AutorizacaoSerialService.Permissao(1L,"SENSOR-0001","hash1"));
            when(auth.autorizar("admin",2L)).thenReturn(new AutorizacaoSerialService.Permissao(2L,"SENSOR-0002","hash2"));
            when(auth.administradorAtivo("admin")).thenReturn(true);
            when(telemetria.receberSerialLocal(anyLong(),eq("admin"),anyString(),anyInt(),anyString(),anyLong())).thenReturn(true);
            when(a.ler(any(byte[].class))).thenAnswer(inv->{byte[] bytes="\n74\n".getBytes(StandardCharsets.US_ASCII);System.arraycopy(bytes,0,inv.getArgument(0),0,bytes.length);return bytes.length;}).thenReturn(-1);
            when(b.ler(any(byte[].class))).thenAnswer(inv->{byte[] bytes="\n125\n".getBytes(StandardCharsets.US_ASCII);System.arraycopy(bytes,0,inv.getArgument(0),0,bytes.length);return bytes.length;});
            service.conectar("admin","COM3",1L,true);
            service.conectar("admin","COM3",1L,true);
            assertThrows(IllegalStateException.class,()->service.conectar("admin","COM3",2L,false));
            assertThrows(IllegalStateException.class,()->service.conectar("admin","COM4",1L,false));
            service.conectar("admin","COM4",2L,false);
            service.ciclo(1L);service.ciclo(2L);assertEquals(2,service.resumo().aguardando());
            service.ciclo(1L);service.ciclo(2L);assertEquals(2,service.resumo().recebendo());
            verify(telemetria).receberSerialLocal(eq(1L),eq("admin"),eq("hash1"),eq(74),anyString(),anyLong());
            verify(telemetria).receberSerialLocal(eq(2L),eq("admin"),eq("hash2"),eq(125),anyString(),anyLong());
            service.ciclo(1L);assertEquals(1,service.resumo().semComunicacao());assertEquals(1,service.resumo().recebendo());
            verify(a).close();doReturn(4001L).when(service).agoraMillis();service.ciclo(1L);
            assertEquals(1,service.resumo().aguardando());service.desconectar(1L);service.ciclo(1L);service.ciclo(2L);
            verify(reconectado).close();verify(b,never()).close();assertEquals(1,service.resumo().recebendo());
            verify(telemetria,times(2)).receberSerialLocal(eq(2L),eq("admin"),eq("hash2"),eq(125),anyString(),anyLong());
        }finally{service.encerrar();}
    }
    @Test void recuperaPreferenciasAntigasSemAbrirPortasDesativadas(){
        var portas=mock(PortasArduino.class);var auth=mock(AutorizacaoSerialService.class);
        var telemetria=mock(TelemetriaBancadaService.class);var configs=mock(ConfiguracaoSerialRepository.class);
        var legado=new com.pbe.soda_caustica_flanges.model.ConfiguracaoSerial("COM3",10L,"admin",false);
        var segundo=new com.pbe.soda_caustica_flanges.model.ConfiguracaoSerial(2L,"COM4",20L,"admin",false);
        when(configs.findAll()).thenReturn(List.of(legado,segundo));
        var service=new ConexaoArduinoService(portas,auth,telemetria,configs);
        try{
            service.run(null);
            assertEquals(2,service.resumo().desconectados());
            assertEquals(List.of(10L,20L),service.estados().stream().map(ConexaoArduinoService.Estado::sensorId).toList());
            verifyNoInteractions(portas,telemetria,auth);
            service.desconectar(10L);
            verify(configs).save(argThat(c->c.getId().equals(1L)&&c.getSensorId().equals(10L)&&!c.isAutomatica()));
        }finally{service.encerrar();}
    }
}
