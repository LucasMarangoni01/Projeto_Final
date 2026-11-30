package com.pbe.soda_caustica_flanges.controller;

import com.pbe.soda_caustica_flanges.model.*;
import com.pbe.soda_caustica_flanges.repository.FlangeRepository;
import com.pbe.soda_caustica_flanges.repository.LeituraSensorRepository;
import org.springframework.beans.factory.annotation.Value;
import java.time.LocalDateTime;
import com.pbe.soda_caustica_flanges.service.SensorService;
import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Controller
@RequestMapping("/sensores")
public class SensorController {

    private final SensorService sensorService;
    private final FlangeRepository flangeRepository;
    private final LeituraSensorRepository leituras;
    @Value("${app.monitoramento.prazo-leitura-minutos:15}")
    private long prazo = 15;

    public SensorController(
            SensorService sensorService,
            FlangeRepository flangeRepository, LeituraSensorRepository leituras) {
        this.sensorService = sensorService;
        this.flangeRepository = flangeRepository;
        this.leituras = leituras;
    }

    @GetMapping
    public String gestao(
            Model model,
            @RequestParam(required = false) String sucesso,
            @RequestParam(required = false) String erro) {
        prepararPagina(model, new SensorDTO(), sucesso, erro);
        return "sensor/gestao";
    }

    @GetMapping("/editar/{id}")
    public String editar(@PathVariable Long id, Model model) {
        Sensor sensor = sensorService.buscarPorId(id);
        if (sensor.isArquivado()) return "redirect:/sensores?erro=Sensor+excluido";
        model.addAttribute("formAberto", true);
        prepararPagina(model, new SensorDTO(sensor), null, null);
        return "sensor/gestao";
    }

    @PostMapping("/salvar")
    public String salvar(
            @Valid @ModelAttribute("sensorDTO") SensorDTO sensorDTO,
            BindingResult result,
            Model model) {

        model.addAttribute("formAberto", true);
        if (result.hasErrors()) {
            prepararPagina(model, sensorDTO, null, null);
            return "sensor/gestao";
        }

        try {
            boolean edicao = sensorDTO.getId() != null;
            sensorService.salvar(sensorDTO);
            return "redirect:/sensores?sucesso=" + (edicao ? "atualizado" : "cadastrado");
        } catch (IllegalArgumentException | org.springframework.dao.DataIntegrityViolationException | org.springframework.dao.ConcurrencyFailureException e) {
            prepararPagina(model, sensorDTO, null, e instanceof IllegalArgumentException ? e.getMessage() : "Não foi possível salvar: identificador duplicado ou alteração concorrente. Confira os dados.");
            return "sensor/gestao";
        }
    }

    @PostMapping("/excluir/{id}")
    public String excluir(@PathVariable Long id, @RequestParam(defaultValue = "false") boolean confirmado,
                          RedirectAttributes redirect) {
        try {
            if (!confirmado) throw new IllegalArgumentException("Confirme a exclusão do sensor.");
            sensorService.excluir(id);
            redirect.addFlashAttribute("sucessoOperacao", "Sensor excluído do inventário ativo. Histórico preservado.");
        } catch (IllegalArgumentException | org.springframework.dao.ConcurrencyFailureException e) {
            redirect.addFlashAttribute("erroOperacao", e instanceof IllegalArgumentException ? e.getMessage() : "O sensor foi alterado por outra operação. Tente novamente.");
        }
        return "redirect:/sensores";
    }

    @PostMapping("/token/{id}")
    public String gerarToken(
            @PathVariable Long id,
            RedirectAttributes redirectAttributes) {
        try {
            String token = sensorService.gerarTokenHardware(id);
            Sensor sensor = sensorService.buscarPorId(id);
            redirectAttributes.addFlashAttribute("tokenGerado", token);
            redirectAttributes.addFlashAttribute("codigoSensorToken", sensor.getCodigoIdentificacao());
            return "redirect:/sensores";
        } catch (IllegalArgumentException e) {
            return "redirect:/sensores?erro=" + java.net.URLEncoder.encode(
                    e.getMessage(), java.nio.charset.StandardCharsets.UTF_8
            );
        }
    }

    private void prepararPagina(
            Model model,
            SensorDTO sensorDTO,
            String sucesso,
            String erro) {

        List<Sensor> todos = sensorService.listarTodos();
        List<Sensor> sensores = todos.stream().filter(s -> !s.isArquivado()).toList();
        List<Long> ids = sensores.stream().filter(s -> s.getFlange() != null && s.getStatus() == StatusSensor.INSTALADO)
                .map(Sensor::getId).toList();
        Map<Long, LeituraSensor> ultimas = ids.isEmpty() ? Map.of() :
                leituras.findUltimasPorSensores(ids).stream().collect(Collectors.toMap(l -> l.getSensor().getId(), l -> l, (a,b) -> a));
        Map<Long, String> comunicacao = new java.util.HashMap<>();
        for (Sensor s : todos) {
            String estado = s.isArquivado() ? "Excluído · histórico" :
                    s.getFlange() == null ? "Sem flange vinculada" :
                    EstadoComunicacaoSensor.avaliar(List.of(s), ultimas, LocalDateTime.now(), prazo).rotulo();
            comunicacao.put(s.getId(), estado);
        }
        model.addAttribute("comunicacao", comunicacao);
        model.addAttribute("disponiveis", sensores.stream().filter(s -> s.isVinculoGerenciavel() && s.getFlange() == null && s.getStatus() == StatusSensor.CADASTRADO).count());
        model.addAttribute("emUtilizacao", sensores.stream().filter(s -> s.getFlange() != null).count());

        // O atributo Java da entidade chama-se "nome_flange".
        // Evitamos Sort por esse nome porque o Spring Data interpreta "_"
        // como separador de propriedades aninhadas (nome.flange).
        List<Flange> flanges = flangeRepository.findAll();
        flanges.sort(Comparator.comparing(
                Flange::getNome_flange,
                Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)
        ));

        Map<Long, List<Sensor>> porFlange = sensores.stream()
                .filter(sensor -> sensor.getFlange() != null)
                .collect(Collectors.groupingBy(
                        sensor -> sensor.getFlange().getId()
                ));

        List<SensorFlangeResumoDTO> cobertura = new ArrayList<>();

        for (Flange flange : flanges) {
            List<Sensor> vinculados = porFlange.getOrDefault(flange.getId(), List.of());
            List<String> tipos = vinculados.stream()
                    .map(Sensor::getTipoDescritivo)
                    .distinct()
                    .toList();

            long instalados = vinculados.stream()
                    .filter(sensor -> sensor.getStatus() == StatusSensor.INSTALADO)
                    .count();

            cobertura.add(new SensorFlangeResumoDTO(
                    flange.getId(),
                    flange.getNome_flange(),
                    flange.getUnidade() == null
                            ? "Sem unidade"
                            : flange.getUnidade().getNome(),
                    vinculados.size(),
                    instalados,
                    tipos
            ));
        }

        long sensoresInstalados = sensores.stream()
                .filter(sensor -> sensor.getStatus() == StatusSensor.INSTALADO)
                .count();

        long sensoresManutencao = sensores.stream()
                .filter(sensor -> sensor.getStatus() == StatusSensor.EM_MANUTENCAO)
                .count();

        long calibracoesVencidas = sensores.stream()
                .filter(Sensor::isCalibracaoVencida)
                .count();

        long flangesSemSensor = cobertura.stream()
                .filter(resumo -> resumo.getTotalSensores() == 0)
                .count();

        model.addAttribute("sensorDTO", sensorDTO);
        model.addAttribute("sensores", todos);
        model.addAttribute("flanges", flanges);
        model.addAttribute("flangesDisponiveis", flanges.stream()
                .filter(flange -> (flange.isAtivo() && (flange.getUnidade() == null
                        || flange.getUnidade().isAtivo()))
                        || (sensorDTO.getFlangeId() != null
                        && flange.getId().equals(sensorDTO.getFlangeId())))
                .toList());
        model.addAttribute("coberturaFlanges", cobertura);
        model.addAttribute("statusSensores", StatusSensor.values());
        model.addAttribute("totalSensores", sensores.size());
        model.addAttribute("sensoresInstalados", sensoresInstalados);
        model.addAttribute("sensoresManutencao", sensoresManutencao);
        model.addAttribute("calibracoesVencidas", calibracoesVencidas);
        model.addAttribute("flangesSemSensor", flangesSemSensor);
        model.addAttribute("sucesso", sucesso);
        model.addAttribute("erro", erro);
    }
}
