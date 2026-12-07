package com.pbe.soda_caustica_flanges.controller;

import com.pbe.soda_caustica_flanges.model.*;
import com.pbe.soda_caustica_flanges.repository.IncidenteRepository;
import com.pbe.soda_caustica_flanges.repository.FlangeRepository;
import com.pbe.soda_caustica_flanges.repository.SensorRepository;
import com.pbe.soda_caustica_flanges.repository.LeituraSensorRepository;
import org.springframework.beans.factory.annotation.Value;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import com.pbe.soda_caustica_flanges.repository.UsuarioRepository;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

/**
 * Alimenta o painel de monitoramento com os 6 alertas reais mais recentes.
 * O endpoint não permite escrever ou criar alertas simulados no banco.
 */
@RestController
@RequestMapping("/api/monitoramento")
public class MonitoramentoEventosController {

    private final UsuarioRepository usuarios;
    private final IncidenteRepository incidentes;
    private final FlangeRepository flanges;
    private final SensorRepository sensores;
    private final LeituraSensorRepository leituras;

    @Value("${app.monitoramento.prazo-leitura-minutos:15}")
    private long prazoLeituraMinutos = 15;

    public MonitoramentoEventosController(
            UsuarioRepository usuarios, IncidenteRepository incidentes,
            FlangeRepository flanges, SensorRepository sensores,
            LeituraSensorRepository leituras) {
        this.usuarios = usuarios;
        this.incidentes = incidentes;
        this.flanges = flanges;
        this.sensores = sensores;
        this.leituras = leituras;
    }

    @GetMapping("/eventos")
    @Transactional(readOnly = true)
    public ResponseEntity<Painel> listar(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
        Usuario usuario = usuarios.findByEmail(authentication.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        if (!usuario.isAtivo()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }

        long totalAtivos;
        List<Incidente> recentes;
        List<Incidente> ativos;
        List<Flange> permitidas;
        List<Long> flangesEmAlerta;
        if (usuario.getRole() == Role.ADMIN) {
            totalAtivos = incidentes.countByDataHoraIsNotNullAndNormalizadoEmIsNull();
            recentes = incidentes.findTop6ByDataHoraIsNotNullOrderByDataHoraDesc();
            ativos = incidentes.findByDataHoraIsNotNullAndNormalizadoEmIsNullOrderByDataHoraDesc();
            permitidas = flanges.findAtivas();
            flangesEmAlerta = incidentes.findIdsFlangesComAlertasAtivos();
        } else {
            Unidade unidade = usuario.getUnidade();
            if (unidade == null || !unidade.isAtivo()) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN);
            }
            totalAtivos = incidentes.countByFlange_Unidade_IdAndDataHoraIsNotNullAndNormalizadoEmIsNull(unidade.getId());
            recentes = incidentes.findTop6ByFlange_Unidade_IdAndDataHoraIsNotNullOrderByDataHoraDesc(
                    unidade.getId());
            ativos = incidentes.findByFlange_Unidade_IdAndDataHoraIsNotNullAndNormalizadoEmIsNullOrderByDataHoraDesc(
                    unidade.getId());
            permitidas = flanges.findAtivasPorUnidade(unidade.getId());
            flangesEmAlerta = incidentes.findIdsFlangesComAlertasAtivosPorUnidade(unidade.getId());
        }
        // Estado visual compartilhado com o primeiro carregamento do Dashboard.
        // Nenhum dispositivo é considerado conectado por estar só cadastrado.
        List<Long> ids = permitidas.stream().map(Flange::getId).toList();
        List<Sensor> sensoresPermitidos = ids.isEmpty()
                ? List.of() : sensores.findByFlange_IdIn(ids);
        List<Long> idsInstalados = sensoresPermitidos.stream()
                .filter(sensor -> sensor.getStatus() == StatusSensor.INSTALADO)
                .map(Sensor::getId)
                .filter(java.util.Objects::nonNull)
                .toList();
        List<LeituraSensor> ultimas = idsInstalados.isEmpty()
                ? List.of() : leituras.findUltimasPorSensores(idsInstalados);
        Map<Long, LeituraSensor> ultimaPorSensor = new HashMap<>();
        for (LeituraSensor leitura : ultimas) {
            if (leitura.getSensor() != null && leitura.getSensor().getId() != null) {
                ultimaPorSensor.put(leitura.getSensor().getId(), leitura);
            }
        }
        Map<Long, List<Sensor>> sensoresPorFlange = new HashMap<>();
        for (Sensor sensor : sensoresPermitidos) {
            for (Flange f : sensor.getFlangesVinculadas()) {
                sensoresPorFlange.computeIfAbsent(f.getId(), id -> new java.util.ArrayList<>()).add(sensor);
            }
        }
        LocalDateTime horarioConsulta = LocalDateTime.now();
        Map<Long, List<Incidente>> ativosPorFlange = ativos.stream()
                .filter(i -> i.getFlange() != null && i.getFlange().getId() != null)
                .collect(Collectors.groupingBy(i -> i.getFlange().getId()));
        List<EstadoVisualFlangeDTO> estados = permitidas.stream()
                .map(flange -> EstadoVisualFlangeDTO.classificar(
                        flange,
                        ativosPorFlange.getOrDefault(flange.getId(), List.of()),
                        EstadoComunicacaoSensor.avaliar(
                                sensoresPorFlange.getOrDefault(flange.getId(), List.of()),
                                ultimaPorSensor, horarioConsulta, prazoLeituraMinutos)))
                .toList();

        List<InventarioFlange> inventario = permitidas.stream().map(flange -> {
            List<Sensor> vinculados = sensoresPorFlange.getOrDefault(flange.getId(), List.of());
            LeituraSensor ultima = vinculados.stream()
                    .map(s -> ultimaPorSensor.get(s.getId()))
                    .filter(java.util.Objects::nonNull)
                    .max(java.util.Comparator.comparing(LeituraSensor::getRecebidaEm)).orElse(null);
            Sensor bruto=vinculados.stream().filter(s->s.isVinculoGerenciavel()&&s.getUltimaAmostraBancadaEm()!=null)
                    .max(java.util.Comparator.comparing(Sensor::getUltimaAmostraBancadaEm)).orElse(null);
            return new InventarioFlange(flange.getId(), vinculados.size(),
                    vinculados.stream().filter(s -> s.getStatus() == StatusSensor.INSTALADO).count(),
                    vinculados.stream().map(Sensor::getTipoDescritivo).distinct().collect(Collectors.joining(", ")),
                    vinculados.stream().map(s -> s.getNomeSensor() + " · " + (s.getModelo() == null ? "Modelo não informado" : s.getModelo()) + " · " + s.getCodigoIdentificacao()).collect(Collectors.joining("; ")),
                    vinculados.stream().map(s -> {
                        EstadoComunicacaoSensor estado = EstadoComunicacaoSensor.avaliar(
                                List.of(s), ultimaPorSensor, horarioConsulta, prazoLeituraMinutos);
                        return s.getCodigoIdentificacao() + ": " + EstadoComunicacaoSensor.rotuloInstalacao(s)
                                + (s.getStatus() == StatusSensor.INSTALADO ? " · " + estado.getComunicacao() : "")
                                + (s.getUltimoValorBruto() == null ? "" : " · última amostra bruta: " + s.getUltimoValorBruto())
                                + " · " + EstadoComunicacaoSensor.integracao(s);
                    }).collect(Collectors.joining("; ")),
                    ultima == null ? null : ultima.getTemperatura(),
                    ultima == null ? null : ultima.getRecebidaEm().toString(),
                    bruto==null?null:bruto.getUltimoValorBruto(),bruto==null?null:bruto.getUltimaAmostraBancadaEm().toString(),
                    bruto==null||!"CONECTADO".equals(com.pbe.soda_caustica_flanges.service.EstadoTelemetriaService.comunicacao(bruto,horarioConsulta))?null:bruto.getTelemetriaFaixa());
        }).toList();
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new Painel(
                        recentes.stream().map(EventoMonitoramentoDTO::de).toList(),
                        flangesEmAlerta,
                        totalAtivos,
                        estados, inventario, sensoresPermitidos.size(), idsInstalados.size()
                ));
    }

    public record InventarioFlange(Long flangeId, int total, long instalados, String tipos, String equipamentos, String comunicacao, Double ultimaTemperatura, String ultimaLeituraEm, Integer valorBruto, String ultimaAmostraEm, String faixaAdc) {}

    public record Painel(List<EventoMonitoramentoDTO> eventos, List<Long> idsFlangesEmAlerta, long totalAlertasAtivos,
                         List<EstadoVisualFlangeDTO> estadosFlanges, List<InventarioFlange> inventario, int totalSensores, int totalSensoresInstalados) {
    }
}
