package com.pbe.soda_caustica_flanges.model;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class EstadoComunicacaoSensorTest {
    private static final LocalDateTime AGORA = LocalDateTime.of(2026, 11, 23, 14, 0);

    private Sensor sensor(long id, StatusSensor status) {
        Sensor sensor = new Sensor();
        sensor.setId(id);
        sensor.setStatus(status);
        sensor.setTipo(TipoSensor.TEMPERATURA_SUPERFICIE);
        return sensor;
    }

    private LeituraSensor leitura(Sensor sensor, LocalDateTime horario) {
        LeituraSensor leitura = new LeituraSensor();
        leitura.setSensor(sensor);
        leitura.setOrigem("MQTT");
        leitura.setTemperatura(20.0);
        leitura.setRecebidaEm(horario);
        return leitura;
    }

    @Test
    void semSensorCadastradoNaoApareceComoFalhaOuNormal() {
        EstadoComunicacaoSensor estado = EstadoComunicacaoSensor.avaliar(
                List.of(), Map.of(), AGORA, 15);
        assertEquals("SEM_SENSOR", estado.codigo());
        assertEquals("SEM SENSOR", estado.rotulo());
        assertTrue(estado.mensagem().contains("não comprova segurança"));
    }

    @Test
    void sensorCadastradoMasNaoInstaladoTemEstadoEspecifico() {
        Sensor registrado = sensor(1, StatusSensor.CADASTRADO);
        EstadoComunicacaoSensor estado = EstadoComunicacaoSensor.avaliar(
                List.of(registrado), Map.of(), AGORA, 15);
        assertEquals("NAO_INSTALADO", estado.codigo());
        assertEquals("AGUARDANDO INSTALAÇÃO", estado.rotulo());
    }

    @Test
    void sensorInstaladoSemPrimeiraLeituraAguardaDados() {
        Sensor instalado = sensor(2, StatusSensor.INSTALADO);
        EstadoComunicacaoSensor estado = EstadoComunicacaoSensor.avaliar(
                List.of(instalado), Map.of(), AGORA, 15);
        assertEquals("AGUARDANDO_DADOS", estado.codigo());
        assertEquals("Aguardando dados", estado.getComunicacao());
        assertEquals("AGUARDANDO DADOS", estado.rotulo());
        assertTrue(estado.mensagem().contains("primeira leitura"));
    }

    @Test
    void leituraAnteriorAReferenciaSinalizaDadosDesatualizados() {
        Sensor instalado = sensor(3, StatusSensor.INSTALADO);
        EstadoComunicacaoSensor estado = EstadoComunicacaoSensor.avaliar(
                List.of(instalado), Map.of(3L, leitura(instalado, AGORA.minusMinutes(16))),
                AGORA, 15);
        assertEquals("LEITURA_DESATUALIZADA", estado.codigo());
        assertEquals("OFFLINE", estado.rotulo());
        assertEquals("Offline", estado.getComunicacao());
        assertTrue(estado.mensagem().contains("Possível interrupção"));
    }

    @Test
    void leituraNoLimiteAindaContaComoRecente() {
        Sensor instalado = sensor(4, StatusSensor.INSTALADO);
        EstadoComunicacaoSensor estado = EstadoComunicacaoSensor.avaliar(
                List.of(instalado), Map.of(4L, leitura(instalado, AGORA.minusMinutes(15))),
                AGORA, 15);
        assertEquals("LEITURA_RECENTE", estado.codigo());
        assertEquals("Online", estado.getComunicacao());
    }

    @Test
    void leituraDeOutroSensorNaoComprovaPrimeiraLeituraDoInstalado() {
        Sensor instalado = sensor(5, StatusSensor.INSTALADO);
        Sensor sensorAntigo = sensor(6, StatusSensor.DESATIVADO);
        EstadoComunicacaoSensor estado = EstadoComunicacaoSensor.avaliar(
                List.of(instalado, sensorAntigo),
                Map.of(6L, leitura(sensorAntigo, AGORA.minusMinutes(1))), AGORA, 15);
        assertEquals("AGUARDANDO_DADOS", estado.codigo());
    }

    @Test
    void multiplosSensoresComUmSemDadosNaoAparecemComoTodosOperando() {
        Sensor comLeitura = sensor(7, StatusSensor.INSTALADO);
        Sensor semLeitura = sensor(8, StatusSensor.INSTALADO);
        EstadoComunicacaoSensor estado = EstadoComunicacaoSensor.avaliar(
                List.of(comLeitura, semLeitura),
                Map.of(7L, leitura(comLeitura, AGORA.minusMinutes(1))), AGORA, 15);
        assertEquals("AGUARDANDO_DADOS", estado.codigo());
        assertTrue(estado.mensagem().contains("1 sensor(es)"));
    }

    @Test
    void dadosAntigosTêmPrioridadeSobrePrimeiraLeituraAusente() {
        Sensor antigo = sensor(9, StatusSensor.INSTALADO);
        Sensor novo = sensor(10, StatusSensor.INSTALADO);
        EstadoComunicacaoSensor estado = EstadoComunicacaoSensor.avaliar(
                List.of(antigo, novo),
                Map.of(9L, leitura(antigo, AGORA.minusMinutes(20))), AGORA, 15);
        assertEquals("LEITURA_DESATUALIZADA", estado.codigo());
    }

    @Test
    void dataFuturaMuitoAdiantadaNaoComprovaLeituraRecente() {
        Sensor instalado = sensor(11, StatusSensor.INSTALADO);
        EstadoComunicacaoSensor estado = EstadoComunicacaoSensor.avaliar(
                List.of(instalado), Map.of(11L, leitura(instalado, AGORA.plusMinutes(3))),
                AGORA, 15);
        assertEquals("LEITURA_DESATUALIZADA", estado.codigo());
    }

    @Test
    void leituraRecenteSemLimiteNaoAfirmaNormalidade() {
        Sensor sensor = sensor(12, StatusSensor.INSTALADO);
        var estado = EstadoComunicacaoSensor.avaliar(List.of(sensor),
                Map.of(12L, leitura(sensor, AGORA)), AGORA, 15);
        assertEquals("Online", estado.getComunicacao());
        assertEquals("Não avaliado", estado.monitoramento());
    }

    @Test
    void primeiraLeituraPerdaERecuperacaoEValidacaoDoLimite() {
        Sensor sensor = sensor(13, StatusSensor.INSTALADO);
        sensor.setLimiteTemperaturaAlerta(30.0);
        LeituraSensor recente = leitura(sensor, AGORA);
        assertEquals("Aguardando dados", EstadoComunicacaoSensor.avaliar(
                List.of(sensor), Map.of(), AGORA, 15).getComunicacao());
        var primeira = EstadoComunicacaoSensor.avaliar(List.of(sensor), Map.of(13L,recente), AGORA,15);
        assertEquals("Online", primeira.getComunicacao());
        assertEquals("Normal", primeira.monitoramento());
        assertEquals("Offline",EstadoComunicacaoSensor.avaliar(List.of(sensor), Map.of(13L,recente), AGORA.plusMinutes(16),15).getComunicacao());
        LeituraSensor nova = leitura(sensor, AGORA.plusMinutes(17));
        nova.setTemperatura(31.0);
        var recuperada = EstadoComunicacaoSensor.avaliar(List.of(sensor), Map.of(13L,nova),AGORA.plusMinutes(17),15);
        assertEquals("Online", recuperada.getComunicacao());
        assertEquals("Alerta", recuperada.monitoramento());
    }

    @Test
    void exercicioOuOrigemNaoVerificadaNaoComprovamComunicacaoFisica() {
        Sensor sensor = sensor(14,StatusSensor.INSTALADO);
        LeituraSensor registro = leitura(sensor, AGORA);
        for (String origem : List.of("SIMULACAO","HARDWARE","NAO_VERIFICADA")) {
            registro.setOrigem(origem);
            assertEquals("Aguardando dados",EstadoComunicacaoSensor.avaliar(
                    List.of(sensor), Map.of(14L,registro),AGORA,15).getComunicacao());
        }
        registro.setOrigem("MQTT");
        sensor.setTipo(TipoSensor.INVENTARIO_GENERICO);
        assertFalse(EstadoComunicacaoSensor.leituraValida(sensor, registro));
    }

    @Test
    void sensorGenericoInstaladoSemPerfilNaoAguardaLeituraImpossivel() {
        Sensor sensor = sensor(15, StatusSensor.INSTALADO);
        for (TipoSensor tipo : List.of(TipoSensor.INVENTARIO_GENERICO, TipoSensor.DETECCAO_GAS)) {
            sensor.setTipo(tipo);
            var estado = EstadoComunicacaoSensor.avaliar(List.of(sensor), Map.of(), AGORA, 15);
            assertEquals("INTEGRACAO_PENDENTE", estado.codigo());
            assertEquals("Integração pendente", estado.getComunicacao());
            assertEquals("Não avaliado", estado.monitoramento());
        }
    }
}
