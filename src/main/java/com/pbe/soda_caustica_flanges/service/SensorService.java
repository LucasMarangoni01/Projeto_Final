package com.pbe.soda_caustica_flanges.service;

import com.pbe.soda_caustica_flanges.model.*;
import com.pbe.soda_caustica_flanges.repository.FlangeRepository;
import com.pbe.soda_caustica_flanges.repository.SensorRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

@Service
public class SensorService {

    private final SensorRepository sensorRepository;
    private final FlangeRepository flangeRepository;

    public SensorService(
            SensorRepository sensorRepository,
            FlangeRepository flangeRepository) {
        this.sensorRepository = sensorRepository;
        this.flangeRepository = flangeRepository;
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
                || normalizar(dados.getModelo()) == null || normalizar(dados.getCodigoIdentificacao()) == null
                || dados.getNomeSensor().trim().length() > 120 || dados.getTipoDescritivo().trim().length() > 120
                || dados.getModelo().trim().length() > 100 || dados.getCodigoIdentificacao().trim().length() > 60) {
            throw new IllegalArgumentException("Informe nome, modelo, tipo e identificador válidos.");
        }

        String codigo = dados.getCodigoIdentificacao().trim().toUpperCase(Locale.ROOT);

        boolean codigoDuplicado = dados.getId() == null
                ? sensorRepository.existsByCodigoIdentificacaoIgnoreCase(codigo)
                : sensorRepository.existsByCodigoIdentificacaoIgnoreCaseAndIdNot(
                        codigo,
                        dados.getId()
                );

        if (codigoDuplicado) {
            throw new IllegalArgumentException(
                    "Já existe um sensor cadastrado com este código de identificação."
            );
        }

        if (dados.getUltimaCalibracao() != null
                && dados.getProximaCalibracao() != null
                && dados.getProximaCalibracao().isBefore(dados.getUltimaCalibracao())) {
            throw new IllegalArgumentException(
                    "A próxima calibração não pode ser anterior à última calibração."
            );
        }

        if (dados.getStatus() == StatusSensor.INSTALADO
                && dados.getDataInstalacao() == null) {
            throw new IllegalArgumentException(
                    "Informe a data de instalação para marcar o sensor como instalado."
            );
        }

        Flange flange = dados.getFlangeId() == null ? null :
                flangeRepository.findParaAlterar(dados.getFlangeId())
                .orElseThrow(() -> new IllegalArgumentException("A flange selecionada não existe."));

        Sensor sensor = dados.getId() == null ? new Sensor() :
                sensorRepository.findParaAlterar(dados.getId())
                .orElseThrow(() -> new IllegalArgumentException("Sensor não encontrado."));

        Long anterior = sensor.getFlange() == null ? null : sensor.getFlange().getId();
        Long destino = flange == null ? null : flange.getId();
        boolean mantendoVinculoExistente = java.util.Objects.equals(anterior, destino);
        if (sensor.isArquivado()) throw new IllegalArgumentException("Sensor excluído do inventário ativo.");
        if (sensor.getId() == null) sensor.setTipo(TipoSensor.INVENTARIO_GENERICO);
        if (sensor.getId() != null && !sensor.getCodigoIdentificacao().equalsIgnoreCase(codigo)) {
            throw new IllegalArgumentException("O identificador de um sensor existente é permanente para preservar o histórico.");
        }
        if (!sensor.isVinculoGerenciavel() && !mantendoVinculoExistente) {
            throw new IllegalArgumentException("O vínculo de instrumentação legada deve ser preservado.");
        }
        if (sensor.getTipo() == TipoSensor.TEMPERATURA_SUPERFICIE
                && dados.getStatus() == StatusSensor.INSTALADO && sensor.getLimiteTemperaturaAlerta() == null) {
            throw new IllegalArgumentException("O limite térmico legado deve ser preservado.");
        }
        if (flange == null && dados.getStatus() == StatusSensor.INSTALADO) {
            throw new IllegalArgumentException("Um sensor sem flange não pode ser marcado como instalado.");
        }
        if (flange != null && (!flange.isAtivo() ||
                (flange.getUnidade() != null && !flange.getUnidade().isAtivo()))
                && !mantendoVinculoExistente) {
            throw new IllegalArgumentException("A flange selecionada não está disponível.");
        }
        if (sensor.isVinculoGerenciavel() && !mantendoVinculoExistente) {
            if (anterior != null && destino != null) {
                throw new IllegalArgumentException("O sensor já possui vínculo. Desvincule-o antes de associar a outra flange.");
            }
            if (destino != null && sensorRepository.findVinculosInventarioParaAlterar(destino, List.of(TipoSensor.DETECCAO_GAS, TipoSensor.INVENTARIO_GENERICO))
                    .stream().anyMatch(outro -> !java.util.Objects.equals(outro.getId(), sensor.getId()))) {
                throw new IllegalArgumentException("A flange já possui sensor do inventário. Use a edição da flange para substituí-lo.");
            }
        }

        if (sensor.getId() == null) sensor.setCodigoIdentificacao(codigo);
        sensor.setNomeSensor(normalizar(dados.getNomeSensor()));
        sensor.setTipoDescritivo(normalizar(dados.getTipoDescritivo()));
        sensor.setFabricante(normalizar(dados.getFabricante()));
        sensor.setModelo(normalizar(dados.getModelo()));
        sensor.setNumeroSerie(normalizar(dados.getNumeroSerie()));
        sensor.alterarVinculo(flange);
        sensor.setStatus(dados.getStatus() == null
                ? StatusSensor.CADASTRADO
                : dados.getStatus());
        sensor.setDataInstalacao(flange == null ? null : dados.getDataInstalacao());
        sensor.setUltimaCalibracao(dados.getUltimaCalibracao());
        sensor.setProximaCalibracao(dados.getProximaCalibracao());
        sensor.setObservacoes(normalizar(dados.getObservacoes()));
        if (sensor.isVinculoGerenciavel()) sensor.setLimiteTemperaturaAlerta(null);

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
