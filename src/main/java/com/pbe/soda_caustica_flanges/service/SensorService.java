package com.pbe.soda_caustica_flanges.service;

import com.pbe.soda_caustica_flanges.model.*;
import com.pbe.soda_caustica_flanges.repository.SensorRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

@Service
public class SensorService {

    private final SensorRepository sensorRepository;
    private final IdentificadorSensorService identificadores;

    public SensorService(
            SensorRepository sensorRepository,
            IdentificadorSensorService identificadores) {
        this.sensorRepository = sensorRepository;
        this.identificadores = identificadores;
    }

    @Transactional(readOnly = true)
    public List<Sensor> listarTodos() {
        return sensorRepository.findAllByOrderByCodigoIdentificacaoAsc();
    }

    @Transactional(readOnly = true)
    public Sensor buscarPorId(Long id) {
        return sensorRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Sensor não encontrado."));
    }

    @Transactional
    public Sensor salvar(SensorDTO dados) {
        if (normalizar(dados.getNomeSensor()) == null || normalizar(dados.getTipoDescritivo()) == null
                || normalizar(dados.getModelo()) == null
                || dados.getNomeSensor().trim().length() > 120 || dados.getTipoDescritivo().trim().length() > 120
                || dados.getModelo().trim().length() > 100
                || (dados.getFabricante() != null && dados.getFabricante().trim().length() > 100)
                || (dados.getObservacoes() != null && dados.getObservacoes().trim().length() > 1000)) {
            throw new IllegalArgumentException("Informe nome, modelo e tipo válidos e respeite os limites dos campos.");
        }

        // A página Sensores só altera metadados. Mesmo um POST manual não muda
        // vínculo, identificador, perfil técnico, instalação ou calibração.
        Sensor sensor = dados.getId() == null ? new Sensor() :
                sensorRepository.findParaAlterar(dados.getId())
                        .orElseThrow(() -> new IllegalArgumentException("Sensor não encontrado."));
        if (sensor.isArquivado()) throw new IllegalArgumentException("Sensor excluído do inventário ativo.");

        if (sensor.getId() == null) {
            sensor.setTipo(TipoSensor.INVENTARIO_GENERICO);
            sensor.setCodigoIdentificacao(identificadores.gerar());
            sensor.setStatus(StatusSensor.CADASTRADO);
        }
        sensor.setNomeSensor(normalizar(dados.getNomeSensor()));
        sensor.setTipoDescritivo(normalizar(dados.getTipoDescritivo()));
        sensor.setFabricante(normalizar(dados.getFabricante()));
        sensor.setModelo(normalizar(dados.getModelo()));
        sensor.setObservacoes(normalizar(dados.getObservacoes()));

        return sensorRepository.saveAndFlush(sensor);
    }

    @Transactional
    public void excluir(Long id) {
        Sensor sensor = sensorRepository.findParaAlterar(id)
                .orElseThrow(() -> new IllegalArgumentException("Sensor não encontrado."));
        if (sensor.isArquivado()) throw new IllegalArgumentException("Sensor já excluído.");
        sensor.arquivar();
        sensorRepository.saveAndFlush(sensor);
    }

    /**
     * Gera uma credencial de alta entropia para um dispositivo.
     * O valor bruto só é devolvido nesta chamada; o banco recebe somente SHA-256.
     */
    @Transactional
    public String gerarTokenHardware(Long sensorId) {
        Sensor sensor = buscarPorId(sensorId);

        // O contrato de telemetria de gas depende do gas-alvo e do modelo validado.
        // Nao emitir credencial que possa ser confundida com integracao funcional.
        if (sensor.isVinculoGerenciavel() || sensor.isArquivado()) {
            throw new IllegalArgumentException(
                    "A integração deste sensor ainda não está homologada. "
                            + "O cadastro descritivo não habilita comunicação física."
            );
        }

        if (sensor.getStatus() == StatusSensor.DESATIVADO) {
            throw new IllegalArgumentException("Não é possível gerar token para sensor desativado.");
        }
        if (sensor.getFlange() == null || !sensor.getFlange().isAtivo()) {
            throw new IllegalArgumentException("A flange vinculada está arquivada ou indisponível.");
        }

        byte[] segredo = new byte[32];
        new SecureRandom().nextBytes(segredo);

        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(segredo);
        sensor.setTokenHardwareHash(hashToken(token));
        sensor.setTokenHardwareGeradoEm(java.time.LocalDateTime.now());
        sensorRepository.save(sensor);

        return token;
    }

    @Transactional(readOnly = true)
    public boolean validarTokenHardware(Sensor sensor, String tokenRecebido) {
        if (sensor == null || sensor.isArquivado() || sensor.isVinculoGerenciavel() || tokenRecebido == null || tokenRecebido.isBlank()
                || sensor.getTokenHardwareHash() == null
                || sensor.getStatus() != StatusSensor.INSTALADO
                || sensor.getFlange() == null
                || !sensor.getFlange().isAtivo()) {
            return false;
        }

        String hashRecebido = hashToken(tokenRecebido);
        return MessageDigest.isEqual(
                sensor.getTokenHardwareHash().getBytes(StandardCharsets.US_ASCII),
                hashRecebido.getBytes(StandardCharsets.US_ASCII)
        );
    }

    private String hashToken(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 indisponível nesta JVM.", e);
        }
    }

    private String normalizar(String valor) {
        return valor == null || valor.isBlank() ? null : valor.trim();
    }
}
