package com.pbe.soda_caustica_flanges.service;
import com.pbe.soda_caustica_flanges.model.*;
import com.pbe.soda_caustica_flanges.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;
import java.time.LocalDateTime;

@Service
public class TelemetriaBancadaService {
    private final SensorRepository sensores;
    private final AmostraBancadaRepository amostras;
    private final SensorService credenciais;
    private final EstadoTelemetriaService estados;
    public TelemetriaBancadaService(SensorRepository sensores, AmostraBancadaRepository amostras, SensorService credenciais, EstadoTelemetriaService estados) {
        this.sensores=sensores; this.amostras=amostras; this.credenciais=credenciais; this.estados=estados;
    }
    /** Amostra de bancada, nunca diagnóstico químico nem acionamento de alarmes. */
    @Transactional
    public boolean receber(String codigo, TelemetriaDTO dados) {
        if (codigo == null || !codigo.matches("[A-Za-z0-9_-]{1,60}") || dados == null
                || dados.getToken() == null || dados.getToken().isBlank() || dados.getToken().length()>128
                || dados.getIdMensagem()==null || !dados.getIdMensagem().matches("[A-Za-z0-9_-]{8,80}")
                || dados.getValorBruto()==null || dados.getValorBruto()<0 || dados.getValorBruto()>65535
                || dados.getTemperaturaC()!=null || dados.getVazamentoDetectado()!=null
                || dados.getColetadaEmEpochMs()==null) throw new IllegalArgumentException("Amostra bruta inválida.");
        long agora=Instant.now().toEpochMilli();
        if (dados.getColetadaEmEpochMs()<agora-60_000 || dados.getColetadaEmEpochMs()>agora+5_000)
            throw new IllegalArgumentException("Amostra antiga ou com horário inválido.");
        Sensor sensor=sensores.findCodigoParaAlterar(codigo).orElseThrow(() -> new IllegalArgumentException("Sensor não cadastrado."));
        if (!sensor.isVinculoGerenciavel() || !credenciais.validarTokenHardware(sensor,dados.getToken()))
            throw new IllegalArgumentException("Dispositivo ou credencial indisponível.");
        if (amostras.existsBySensor_IdAndCodigoMensagem(sensor.getId(),dados.getIdMensagem())) return false;
        LocalDateTime recebida=LocalDateTime.now();
        amostras.saveAndFlush(new AmostraBancada(sensor,dados.getIdMensagem(),dados.getValorBruto(),dados.getColetadaEmEpochMs(),recebida));
        estados.registrar(sensor,dados.getValorBruto(),recebida);
        sensor.registrarAmostraBancada(dados.getValorBruto(),recebida);
        return true;
    }
}
