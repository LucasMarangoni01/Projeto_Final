package com.pbe.soda_caustica_flanges.service;

import com.pbe.soda_caustica_flanges.model.*;
import com.pbe.soda_caustica_flanges.repository.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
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
                        String situacao, boolean vinculado) {
        public Long getId() { return id; }
        public String getSituacao() { return situacao; }
        public String getRotulo() {
            return nome + " · " + modelo + " · " + identificador + (vinculado ? " (vinculado)" : "");
        }
    }

    @Transactional(readOnly = true)
    public List<Opcao> opcoes(Long flangeId) {
        List<Sensor> elegiveis = sensores.findAllByOrderByCodigoIdentificacaoAsc().stream()
                .filter(Sensor::isVinculoGerenciavel)
                .filter(s -> !s.isArquivado())
                .filter(s -> pertence(s, flangeId) || (s.getFlange() == null && s.getStatus() == StatusSensor.CADASTRADO))
                .toList();
        List<Long> ids = elegiveis.stream().filter(s -> pertence(s, flangeId) && s.getStatus() == StatusSensor.INSTALADO)
                .map(Sensor::getId).toList();
        Map<Long, LeituraSensor> ultimas = ids.isEmpty() ? Map.of() :
                leituras.findUltimasPorSensores(ids).stream().collect(Collectors.toMap(
                        l -> l.getSensor().getId(), l -> l, (a,b) -> a));
        LocalDateTime agora = LocalDateTime.now();
        return elegiveis.stream().map(s -> {
            boolean vinculado = pertence(s, flangeId);
            String situacao = vinculado
                    ? EstadoComunicacaoSensor.avaliar(List.of(s), ultimas, agora, prazo).rotulo()
                    : "Disponível para vínculo";
            return new Opcao(s.getId(), s.getNomeSensor() + " · " + s.getTipoDescritivo() +
                    (s.getFabricante() == null ? "" : " · " + s.getFabricante()),
                    s.getModelo() == null ? "Modelo não informado" : s.getModelo(),
                    s.getCodigoIdentificacao(), situacao, vinculado);
        }).toList();
    }

    private static boolean pertence(Sensor sensor, Long flangeId) {
        return flangeId != null && sensor.getFlange() != null
                && flangeId.equals(sensor.getFlange().getId());
    }

    /** Salva os dados e o vínculo em uma só transação; falha não deixa cadastro parcial. */
    @Transactional
    public Flange salvar(Flange dados, String selecao) {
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
            Sensor escolhido = null;
            if (!selecao.isBlank()) {
                Long id;
                try { id = Long.valueOf(selecao); }
                catch (NumberFormatException ex) { throw new IllegalArgumentException("Selecione um sensor válido."); }
                escolhido = atuais.stream().filter(s -> id.equals(s.getId())).findFirst()
                        .orElseGet(() -> sensores.findParaAlterar(id)
                                .orElseThrow(() -> new IllegalArgumentException("Sensor não encontrado.")));
                if (!escolhido.isVinculoGerenciavel() || escolhido.isArquivado()
                        || (escolhido.getStatus() != StatusSensor.CADASTRADO && !pertence(escolhido, flange.getId()))) {
                    throw new IllegalArgumentException("O sensor selecionado não está disponível.");
                }
                if (escolhido.getFlange() != null && !pertence(escolhido, flange.getId())) {
                    throw new IllegalArgumentException("Este sensor já está vinculado a outra flange. Selecione outro.");
                }
            }
            // Altera apenas vínculos do inventário; instrumentação legada permanece preservada.
            for (Sensor atual : atuais) {
                if (escolhido == null || !Objects.equals(atual.getId(), escolhido.getId())) {
                    atual.alterarVinculo(null);
                    sensores.save(atual);
                }
            }
            if (escolhido != null && !pertence(escolhido, flange.getId())) {
                escolhido.alterarVinculo(flange);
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
