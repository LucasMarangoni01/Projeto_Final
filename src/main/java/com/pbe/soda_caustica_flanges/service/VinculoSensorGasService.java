package com.pbe.soda_caustica_flanges.service;

import com.pbe.soda_caustica_flanges.model.*;
import com.pbe.soda_caustica_flanges.repository.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class VinculoSensorGasService {
    private final FlangeRepository flanges;
    private final SensorRepository sensores;
    private final LeituraSensorRepository leituras;

    @Value("${app.monitoramento.prazo-leitura-minutos:15}")
    private long prazo = 15;

    public VinculoSensorGasService(FlangeRepository flanges, SensorRepository sensores,
                                   LeituraSensorRepository leituras) {
        this.flanges = flanges;
        this.sensores = sensores;
        this.leituras = leituras;
    }

    public record Opcao(Long id, String nome, String modelo, String identificador,
                        String situacao, boolean vinculado, boolean instalado, boolean selecionavel, boolean confirmavel) {
        public Long getId() { return id; }
        public String getSituacao() { return situacao; }
        public boolean isInstalado() { return instalado; }
        public boolean isSelecionavel() { return selecionavel; }
        public boolean isConfirmavel() { return confirmavel; }
        public String getRotulo() {
            return nome + " · " + modelo + " · " + identificador + (selecionavel ? "" : " — " + situacao);
        }
    }

    @Transactional(readOnly = true)
    public List<Opcao> opcoes(Long flangeId) {
        List<Sensor> elegiveis = sensores.findAllByOrderByCodigoIdentificacaoAsc().stream()
                .filter(Sensor::isVinculoGerenciavel)
                .filter(s -> !s.isArquivado())
                .toList();
        List<Long> ids = elegiveis.stream().filter(s -> pertence(s, flangeId) && s.getStatus() == StatusSensor.INSTALADO)
                .map(Sensor::getId).toList();
        Map<Long, LeituraSensor> ultimas = ids.isEmpty() ? Map.of() :
                leituras.findUltimasPorSensores(ids).stream().collect(Collectors.toMap(
                        l -> l.getSensor().getId(), l -> l, (a,b) -> a));
        LocalDateTime agora = LocalDateTime.now();
        return elegiveis.stream().map(s -> {
            boolean pertenceAqui = pertence(s, flangeId);
            boolean vinculado = pertenceAqui && s.isVinculoGerenciavel();
            boolean livre = s.getFlange() == null && s.getStatus() == StatusSensor.CADASTRADO;
            boolean selecionavel = s.isVinculoGerenciavel() && (vinculado || livre);
            boolean confirmavel = selecionavel && (s.getStatus() == StatusSensor.CADASTRADO || s.getStatus() == StatusSensor.INSTALADO);
            String situacao;
            if (s.getFlange() != null && !pertenceAqui) {
                situacao = "Indisponível · vinculado a " + s.getFlange().getNomeFlange()
                        + (s.getFlange().isAtivo() ? "" : " (arquivada)");
            } else if (!s.isVinculoGerenciavel()) {
                situacao = "Instrumentação legada · vínculo preservado";
            } else if (vinculado) {
                situacao = s.getStatus() == StatusSensor.INSTALADO
                        ? "Instalado · " + EstadoComunicacaoSensor.avaliar(List.of(s), ultimas, agora, prazo).getComunicacao()

                        : EstadoComunicacaoSensor.rotuloInstalacao(s);
            } else if (livre) {
                situacao = "Disponível";
            } else {
                situacao = "Indisponível · " + s.getStatus().getDescricao();
            }
            return new Opcao(s.getId(), s.getNomeSensor() + " · " + s.getTipoDescritivo() +
                    (s.getFabricante() == null ? "" : " · " + s.getFabricante()),
                    s.getModelo() == null ? "Modelo não informado" : s.getModelo(),
                    s.getCodigoIdentificacao(), situacao, vinculado, s.getStatus() == StatusSensor.INSTALADO, selecionavel, confirmavel);
        }).toList();
    }

    public record ResumoSensor(String modelo, String identificador, String instalacao,
                              String comunicacao, String detalhe) {
        public String getModelo() { return modelo; }
        public String getIdentificador() { return identificador; }
        public String getInstalacao() { return instalacao; }
        public String getComunicacao() { return comunicacao; }
        public String getDetalhe() { return detalhe; }
    }

    @Transactional(readOnly = true)
    public Map<Long, List<ResumoSensor>> resumoPorFlange(List<Long> flangeIds) {
        if (flangeIds.isEmpty()) return Map.of();
        List<Sensor> vinculados = sensores.findByFlange_IdIn(flangeIds).stream()
                .filter(s -> !s.isArquivado()).toList();
        List<Long> ids = vinculados.stream().filter(s -> s.getStatus() == StatusSensor.INSTALADO)
                .map(Sensor::getId).toList();
        Map<Long, LeituraSensor> ultimas = ids.isEmpty() ? Map.of() :
                leituras.findUltimasPorSensores(ids).stream().collect(Collectors.toMap(
                        l -> l.getSensor().getId(), l -> l, (a,b) -> a));
        LocalDateTime agora = LocalDateTime.now();
        Map<Long, List<ResumoSensor>> resumo = new HashMap<>();
        for (Sensor sensor : vinculados) {
            EstadoComunicacaoSensor estado = EstadoComunicacaoSensor.avaliar(List.of(sensor), ultimas, agora, prazo);
            resumo.computeIfAbsent(sensor.getFlange().getId(), id -> new ArrayList<>()).add(
                    new ResumoSensor(sensor.getModelo() == null ? sensor.getNomeSensor() : sensor.getModelo(),
                            sensor.getCodigoIdentificacao(), EstadoComunicacaoSensor.rotuloInstalacao(sensor),
                            estado.getComunicacao(), estado.mensagem() + " " + EstadoComunicacaoSensor.integracao(sensor)));
        }
        return resumo;
    }

    private static boolean pertence(Sensor sensor, Long flangeId) {
        return flangeId != null && sensor.getFlange() != null
                && flangeId.equals(sensor.getFlange().getId());
    }

    /** Salva os dados e o vínculo em uma só transação; falha não deixa cadastro parcial. */
    @Transactional
    public Flange salvar(Flange dados, String selecao) {
        return salvar(dados, selecao, false);
    }

    @Transactional
    public Flange salvar(Flange dados, String selecao, boolean confirmarInstalacao) {
        return salvar(dados, selecao, confirmarInstalacao, null);
    }

    @Transactional
    public Flange salvar(Flange dados, String selecao, boolean confirmarInstalacao, String vinculosOriginais) {
        if (dados.getDataEntrada() == null) throw new IllegalArgumentException("Informe a data de entrada.");
        if (confirmarInstalacao && (selecao == null || selecao.isBlank() || "manter".equals(selecao))) {
            throw new IllegalArgumentException("Selecione um sensor para registrar a instalação.");
        }
        if (dados.getUnidade() == null || !dados.getUnidade().isAtivo()) {
            throw new IllegalArgumentException("Selecione uma unidade ativa.");
        }
        boolean novo = dados.getId() == null;
        Flange flange;
        if (novo) {
            dados.setStatus(StatusFlange.NORMAL);
            dados.setAtivo(true);
            flange = flanges.saveAndFlush(dados);
        } else {
            flange = flanges.findParaAlterar(dados.getId())
                    .filter(Flange::isAtivo)
                    .orElseThrow(() -> new IllegalArgumentException("Flange indisponível para edição."));
        }
        // Parâmetro ausente (clientes anteriores) e "manter" não removem vínculos.
        if (selecao != null && !"manter".equals(selecao)) {
            List<Sensor> atuais = sensores.findVinculosInventarioParaAlterar(flange.getId(), List.of(TipoSensor.DETECCAO_GAS, TipoSensor.INVENTARIO_GENERICO));
            if (vinculosOriginais != null) {
                String atuaisIds = atuais.stream().map(sensor -> sensor.getId().toString())
                        .sorted().collect(Collectors.joining(","));
                if (!atuaisIds.equals(vinculosOriginais)) {
                    throw new IllegalArgumentException("O vínculo foi alterado por outra sessão. Confira as informações antes de salvar novamente.");
                }
            }
            Sensor escolhido = null;
            if (!selecao.isBlank()) {
                Long id;
                try { id = Long.valueOf(selecao); }
                catch (NumberFormatException ex) { throw new IllegalArgumentException("Selecione um sensor válido."); }
                escolhido = atuais.stream().filter(s -> id.equals(s.getId())).findFirst()
                        .orElseGet(() -> sensores.findParaAlterar(id)
                                .orElseThrow(() -> new IllegalArgumentException("Sensor não encontrado.")));
                if (escolhido.getFlange() != null && !pertence(escolhido, flange.getId())) {
                    throw new IllegalArgumentException("Este sensor já está vinculado a outra flange. Desvincule-o primeiro.");
                }
                if (!escolhido.isVinculoGerenciavel() || escolhido.isArquivado()
                        || (escolhido.getStatus() != StatusSensor.CADASTRADO && !pertence(escolhido, flange.getId()))) {
                    throw new IllegalArgumentException("O sensor selecionado não está disponível.");
                }
            }
            // Altera apenas vínculos do inventário; instrumentação legada permanece preservada.
            for (Sensor atual : atuais) {
                if (escolhido == null || !Objects.equals(atual.getId(), escolhido.getId())) {
                    atual.alterarVinculo(null);
                    sensores.save(atual);
                }
            }
            if (escolhido != null) {
                if (!pertence(escolhido, flange.getId())) escolhido.alterarVinculo(flange);
                if (confirmarInstalacao) {
                    if (escolhido.getStatus() != StatusSensor.CADASTRADO && escolhido.getStatus() != StatusSensor.INSTALADO) {
                        throw new IllegalArgumentException("O sensor está indisponível para registro de instalação.");
                    }
                    // Registro administrativo de instalação já confirmada pela equipe responsável.
                    // Não habilita credenciais, comunicação ou detecção física.
                    if (escolhido.getStatus() != StatusSensor.INSTALADO) {
                        escolhido.setStatus(StatusSensor.INSTALADO);
                        escolhido.setDataInstalacao(LocalDate.now());
                    }
                }
                sensores.save(escolhido);
            }
        }
        if (!novo) {
            flange.setNomeFlange(dados.getNomeFlange());
            flange.setLocalizacao(dados.getLocalizacao());
            flange.setTempAmbiente(dados.getTempAmbiente());
            flange.setDataEntrada(dados.getDataEntrada());
            flange.setUnidade(dados.getUnidade());
            flange.setFoto(dados.getFoto());
        }
        return flanges.saveAndFlush(flange);
    }
}
